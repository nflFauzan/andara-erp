package com.andara.erp.service;

import com.andara.erp.common.exception.AppException;
import com.andara.erp.common.exception.ErrorCode;
import com.andara.erp.dto.payment.AllocationItemRequest;
import com.andara.erp.dto.payment.CreatePaymentRequest;
import com.andara.erp.dto.payment.PaymentAllocationDTO;
import com.andara.erp.dto.payment.PaymentDTO;
import com.andara.erp.entity.*;
import com.andara.erp.repository.CustomerRepository;
import com.andara.erp.repository.InvoiceRepository;
import com.andara.erp.repository.PaymentAllocationRepository;
import com.andara.erp.repository.PaymentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final InvoiceRepository invoiceRepository;
    private final CustomerRepository customerRepository;
    private final NumberingService numberingService;
    private final DepositService depositService;
    private final AuditLogService auditLogService;

    public PaymentService(
            PaymentRepository paymentRepository,
            PaymentAllocationRepository paymentAllocationRepository,
            InvoiceRepository invoiceRepository,
            CustomerRepository customerRepository,
            NumberingService numberingService,
            DepositService depositService,
            AuditLogService auditLogService
    ) {
        this.paymentRepository = paymentRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
        this.invoiceRepository = invoiceRepository;
        this.customerRepository = customerRepository;
        this.numberingService = numberingService;
        this.depositService = depositService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Page<PaymentDTO> getPaymentList(
            String search,
            Long customerId,
            PaymentStatus status,
            PaymentMethod method,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    ) {
        String searchPattern = (search != null && !search.trim().isEmpty())
                ? "%" + search.trim().toLowerCase() + "%"
                : null;

        Page<Payment> page = paymentRepository.findWithFilters(
                searchPattern,
                customerId,
                status,
                method,
                startDate,
                endDate,
                pageable
        );

        return page.map(this::mapToDTO);
    }

    @Transactional(readOnly = true)
    public PaymentDTO getPaymentById(Long id) {
        Payment payment = paymentRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.PAYMENT_NOT_FOUND, "Pembayaran dengan ID " + id + " tidak ditemukan"));
        return mapToDTO(payment);
    }

    @Transactional
    public PaymentDTO createPayment(CreatePaymentRequest request, String username) {
        // Concurrency lock on Customer
        Customer customer = customerRepository.findByIdForUpdate(request.getCustomerId())
                .orElseThrow(() -> new AppException(ErrorCode.CUSTOMER_NOT_FOUND, "Customer tidak ditemukan"));

        if (!customer.isActive()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Customer tidak aktif");
        }

        // Determine Cash vs Deposit breakdown
        BigDecimal cashAmount = request.getCashAmount();
        BigDecimal depositAmount = request.getDepositAmount();

        if (cashAmount == null && depositAmount == null) {
            // Legacy / simple request fallback
            if (request.getPaymentMethod() == PaymentMethod.DEPOSIT) {
                depositAmount = request.getAmount();
                cashAmount = BigDecimal.ZERO;
            } else {
                cashAmount = request.getAmount();
                depositAmount = BigDecimal.ZERO;
            }
        } else {
            if (cashAmount == null) cashAmount = BigDecimal.ZERO;
            if (depositAmount == null) depositAmount = BigDecimal.ZERO;
        }

        if (cashAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Nominal kas/bank tidak boleh negatif");
        }
        if (depositAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Nominal potongan deposit tidak boleh negatif");
        }

        BigDecimal paymentAmount = cashAmount.add(depositAmount);
        if (paymentAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Total nominal pembayaran harus lebih dari 0");
        }

        // 1. Calculate and validate allocations
        BigDecimal totalAllocated = BigDecimal.ZERO;
        BigDecimal totalDiscount = BigDecimal.ZERO;
        List<AllocationItemRequest> allocationRequests = request.getAllocations() != null ? request.getAllocations() : new ArrayList<>();
        Set<Long> seenInvoiceIds = new HashSet<>();

        for (AllocationItemRequest item : allocationRequests) {
            if (item.getInvoiceId() == null) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Invoice wajib dipilih untuk alokasi");
            }
            if (!seenInvoiceIds.add(item.getInvoiceId())) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Faktur yang sama tidak boleh dialokasikan lebih dari satu kali dalam satu pembayaran");
            }
            BigDecimal itemAmount = item.getAmount() != null ? item.getAmount() : BigDecimal.ZERO;
            BigDecimal itemDiscount = item.getDiscountAmount() != null ? item.getDiscountAmount() : BigDecimal.ZERO;

            if (itemAmount.compareTo(BigDecimal.ZERO) < 0) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Nominal alokasi tidak boleh negatif");
            }
            if (itemDiscount.compareTo(BigDecimal.ZERO) < 0) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Nominal potongan pelunasan tidak boleh negatif");
            }
            if (itemAmount.add(itemDiscount).compareTo(BigDecimal.ZERO) <= 0) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Nominal alokasi atau potongan pelunasan harus lebih dari 0");
            }
            totalAllocated = totalAllocated.add(itemAmount);
            totalDiscount = totalDiscount.add(itemDiscount);
        }

        // Invariant: SUM(payment allocations) <= payment.amount
        if (totalAllocated.compareTo(paymentAmount) > 0) {
            throw new AppException(
                    ErrorCode.PAYMENT_OVER_ALLOCATED,
                    "Total alokasi (Rp " + totalAllocated + ") melebihi total nominal pembayaran (Rp " + paymentAmount + ")"
            );
        }

        // Deposit Invariants
        if (depositAmount.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal currentDeposit = depositService.getDepositBalance(customer.getId());
            if (currentDeposit.compareTo(depositAmount) < 0) {
                throw new AppException(
                        ErrorCode.DEPOSIT_INSUFFICIENT,
                        "Saldo deposit customer tidak mencukupi (Tersedia: Rp " + currentDeposit + ", Dibutuhkan: Rp " + depositAmount + ")"
                );
            }
            // Deposit deduction cannot exceed totalAllocated
            if (depositAmount.compareTo(totalAllocated) > 0) {
                throw new AppException(
                        ErrorCode.INVALID_REQUEST,
                        "Potongan deposit (Rp " + depositAmount + ") tidak boleh melebihi total tagihan faktur yang dialokasikan (Rp " + totalAllocated + ")"
                );
            }
        }

        // 2. Generate Payment Number concurrency-safe
        LocalDate paymentDate = request.getPaymentDate() != null ? request.getPaymentDate() : LocalDate.now();
        String paymentNumber = numberingService.generateNextNumber(DocumentType.PEMBAYARAN, paymentDate);

        // 3. Initialize Payment entity
        Payment payment = new Payment();
        payment.setNumber(paymentNumber);
        payment.setCustomer(customer);
        payment.setDate(paymentDate);
        payment.setAmount(paymentAmount);
        payment.setCashAmount(cashAmount);
        payment.setDepositAmount(depositAmount);

        if (cashAmount.compareTo(BigDecimal.ZERO) > 0) {
            payment.setPaymentMethod(request.getPaymentMethod() != null && request.getPaymentMethod() != PaymentMethod.DEPOSIT
                    ? request.getPaymentMethod()
                    : PaymentMethod.BANK_TRANSFER);
            payment.setDestinationAccount(request.getDestinationAccount());
        } else {
            payment.setPaymentMethod(PaymentMethod.DEPOSIT);
            payment.setDestinationAccount(
                    request.getDestinationAccount() != null && !request.getDestinationAccount().isBlank()
                            ? request.getDestinationAccount()
                            : "Saldo Deposit Customer"
            );
        }

        payment.setReference(request.getReference());
        payment.setNotes(request.getNotes());
        payment.setStatus(PaymentStatus.CONFIRMED);
        payment.setCreatedBy(username);
        payment.setUpdatedBy(username);

        Payment savedPayment = paymentRepository.save(payment);

        // 4. Process invoice allocations
        for (AllocationItemRequest item : allocationRequests) {
            Invoice invoice = invoiceRepository.findByIdForUpdate(item.getInvoiceId())
                    .orElseThrow(() -> new AppException(ErrorCode.INVOICE_NOT_FOUND, "Faktur dengan ID " + item.getInvoiceId() + " tidak ditemukan"));

            if (invoice.isDeleted()) {
                throw new AppException(ErrorCode.INVOICE_NOT_FOUND, "Faktur dengan ID " + item.getInvoiceId() + " tidak ditemukan");
            }

            // Invariant: Invoice must belong to the customer
            if (!invoice.getCustomer().getId().equals(customer.getId())) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Faktur " + invoice.getNumber() + " bukan milik customer " + customer.getName());
            }

            if (invoice.getStatus() == InvoiceStatus.CANCELLED) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Faktur " + invoice.getNumber() + " telah dibatalkan");
            }

            if (invoice.getPaymentStatus() == InvoicePaymentStatus.PAID) {
                throw new AppException(ErrorCode.INVOICE_ALREADY_PAID, "Faktur " + invoice.getNumber() + " sudah lunas");
            }

            BigDecimal itemAmount = item.getAmount() != null ? item.getAmount() : BigDecimal.ZERO;
            BigDecimal itemDiscount = item.getDiscountAmount() != null ? item.getDiscountAmount() : BigDecimal.ZERO;
            BigDecimal totalSettled = itemAmount.add(itemDiscount);

            BigDecimal outstanding = invoice.getOutstanding();
            if (totalSettled.compareTo(outstanding) > 0) {
                throw new AppException(
                        ErrorCode.INVALID_REQUEST,
                        "Total alokasi dan potongan untuk Faktur " + invoice.getNumber() + " (Rp " + totalSettled + ") melebihi sisa tagihan (Rp " + outstanding + ")"
                );
            }

            // Create allocation record
            PaymentAllocation allocation = new PaymentAllocation(
                    savedPayment,
                    invoice,
                    itemAmount,
                    itemDiscount,
                    item.getNotes(),
                    username
            );
            savedPayment.addAllocation(allocation);

            // Update invoice paidAmount (settled amount = cash/deposit allocation + write-off discount) and derived status
            invoice.setPaidAmount(invoice.getPaidAmount().add(totalSettled));
            invoice.updatePaymentStatus();
            invoiceRepository.save(invoice);
        }

        // 5. Overpayment / Excess handling AND Deposit deduction
        if (depositAmount.compareTo(BigDecimal.ZERO) > 0) {
            depositService.recordDepositUsed(
                    customer,
                    depositAmount,
                    "PAYMENT",
                    savedPayment.getId(),
                    request.getNotes() != null && !request.getNotes().isBlank()
                            ? request.getNotes()
                            : "Penggunaan Saldo Deposit untuk transaksi " + savedPayment.getNumber(),
                    username
            );
        }

        BigDecimal excess = paymentAmount.subtract(totalAllocated);
        if (excess.compareTo(BigDecimal.ZERO) > 0) {
            depositService.recordDepositIn(
                    customer,
                    excess,
                    "PAYMENT",
                    savedPayment.getId(),
                    "Kelebihan pembayaran kas dari transaksi " + savedPayment.getNumber(),
                    username
            );
        }

        Payment finalPayment = paymentRepository.save(savedPayment);
        String discountSuffix = totalDiscount.compareTo(BigDecimal.ZERO) > 0
                ? ", Potongan/Write-off: Rp" + totalDiscount
                : "";
        String auditDesc;
        if (cashAmount.compareTo(BigDecimal.ZERO) > 0 && depositAmount.compareTo(BigDecimal.ZERO) > 0) {
            auditDesc = "Pembayaran kombinasi dibuat: " + finalPayment.getNumber() + " total Rp" + finalPayment.getAmount() +
                    " (Kas: Rp" + cashAmount + ", Potong Deposit: Rp" + depositAmount + ", Alokasi: Rp" + totalAllocated + discountSuffix + ")";
        } else if (depositAmount.compareTo(BigDecimal.ZERO) > 0) {
            auditDesc = "Pembayaran via Saldo Deposit dibuat: " + finalPayment.getNumber() + " nominal Rp" + finalPayment.getAmount() + " (Alokasi: Rp" + totalAllocated + discountSuffix + ")";
        } else {
            auditDesc = "Pembayaran kas dibuat: " + finalPayment.getNumber() + " nominal Rp" + finalPayment.getAmount() + " (Alokasi: Rp" + totalAllocated + discountSuffix + ", Surplus Deposit: Rp" + excess + ")";
        }
        auditLogService.log("CREATE_PAYMENT", "PAYMENT", finalPayment.getId(), null, auditDesc);
        return mapToDTO(finalPayment);
    }

    @Transactional
    public PaymentDTO cancelPayment(Long id, String username) {
        Payment payment = paymentRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.PAYMENT_NOT_FOUND, "Pembayaran tidak ditemukan"));

        if (payment.getStatus() == PaymentStatus.CANCELLED) {
            throw new AppException(ErrorCode.CONFLICT, "Pembayaran sudah dibatalkan sebelumnya");
        }

        Customer customer = customerRepository.findByIdForUpdate(payment.getCustomer().getId())
                .orElseThrow(() -> new AppException(ErrorCode.CUSTOMER_NOT_FOUND, "Customer tidak ditemukan"));

        // If this payment used deposit, refund it back to customer deposit
        if (payment.getDepositAmount() != null && payment.getDepositAmount().compareTo(BigDecimal.ZERO) > 0) {
            depositService.recordDepositIn(
                    customer,
                    payment.getDepositAmount(),
                    "PAYMENT_CANCEL",
                    payment.getId(),
                    "Pengembalian saldo deposit akibat pembatalan transaksi " + payment.getNumber(),
                    username
            );
        }

        // If this payment created excess deposit, check if deposit has already been spent
        BigDecimal excess = payment.getExcessAmount();
        if (excess.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal currentDeposit = depositService.getDepositBalance(customer.getId());
            if (currentDeposit.compareTo(excess) < 0) {
                throw new AppException(
                        ErrorCode.CONFLICT,
                        "Tidak dapat membatalkan pembayaran: Kelebihan deposit Rp " + excess + " telah digunakan sebagian/seluruhnya pada transaksi lain."
                );
            }

            depositService.recordDepositRefund(
                    customer,
                    excess,
                    "PAYMENT_CANCEL",
                    payment.getId(),
                    "Pembatalan kelebihan pembayaran " + payment.getNumber(),
                    username
            );
        }

        // Roll back invoice payments (both real allocated amount and write-off discountAmount)
        for (PaymentAllocation allocation : payment.getAllocations()) {
            Invoice invoice = invoiceRepository.findByIdForUpdate(allocation.getInvoice().getId())
                    .orElseThrow(() -> new AppException(ErrorCode.INVOICE_NOT_FOUND, "Faktur tidak ditemukan"));

            BigDecimal newPaid = invoice.getPaidAmount().subtract(allocation.getTotalSettled()).max(BigDecimal.ZERO);
            invoice.setPaidAmount(newPaid);
            invoice.updatePaymentStatus();
            invoiceRepository.save(invoice);
        }

        payment.setStatus(PaymentStatus.CANCELLED);
        payment.setUpdatedBy(username);
        payment.setUpdatedAt(OffsetDateTime.now());

        Payment saved = paymentRepository.save(payment);
        auditLogService.log(
                "CANCEL_PAYMENT",
                "PAYMENT",
                saved.getId(),
                "Status: CONFIRMED, Amount: Rp" + saved.getAmount(),
                "Status: CANCELLED oleh " + username
        );
        return mapToDTO(saved);
    }

    public PaymentDTO mapToDTO(Payment entity) {
        PaymentDTO dto = new PaymentDTO();
        dto.setId(entity.getId());
        dto.setNumber(entity.getNumber());
        dto.setDate(entity.getDate());
        dto.setAmount(entity.getAmount());
        dto.setCashAmount(entity.getCashAmount());
        dto.setDepositAmount(entity.getDepositAmount());
        dto.setPaymentMethod(entity.getPaymentMethod());
        dto.setDestinationAccount(entity.getDestinationAccount());
        dto.setReference(entity.getReference());
        dto.setNotes(entity.getNotes());
        dto.setStatus(entity.getStatus());
        dto.setCreatedAt(entity.getCreatedAt());
        dto.setUpdatedAt(entity.getUpdatedAt());
        dto.setCreatedBy(entity.getCreatedBy());
        dto.setUpdatedBy(entity.getUpdatedBy());

        if (entity.getCustomer() != null) {
            dto.setCustomerId(entity.getCustomer().getId());
            dto.setCustomerName(entity.getCustomer().getName());
            dto.setCustomerCode(entity.getCustomer().getCode());
        }

        BigDecimal allocated = entity.getAllocatedAmount();
        dto.setAllocatedAmount(allocated);
        dto.setTotalDiscountAmount(entity.getTotalDiscountAmount());
        dto.setExcessAmount(entity.getExcessAmount());

        List<PaymentAllocationDTO> allocationDTOs = entity.getAllocations().stream().map(a -> {
            PaymentAllocationDTO aDto = new PaymentAllocationDTO();
            aDto.setId(a.getId());
            aDto.setPaymentId(entity.getId());
            aDto.setPaymentNumber(entity.getNumber());
            aDto.setAllocatedAmount(a.getAmount());
            aDto.setDiscountAmount(a.getDiscountAmount());
            aDto.setNotes(a.getNotes());
            aDto.setCreatedAt(a.getCreatedAt());
            aDto.setCreatedBy(a.getCreatedBy());

            if (a.getInvoice() != null) {
                aDto.setInvoiceId(a.getInvoice().getId());
                aDto.setInvoiceNumber(a.getInvoice().getNumber());
                aDto.setInvoiceDate(a.getInvoice().getDate());
                aDto.setInvoiceTotalAmount(a.getInvoice().getTotalAmount());
                aDto.setInvoicePaidAmount(a.getInvoice().getPaidAmount());
                aDto.setInvoiceOutstanding(a.getInvoice().getOutstanding());
            }
            return aDto;
        }).collect(Collectors.toList());

        dto.setAllocations(allocationDTOs);
        return dto;
    }
}
