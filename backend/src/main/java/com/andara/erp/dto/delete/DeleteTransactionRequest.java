package com.andara.erp.dto.delete;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class DeleteTransactionRequest {

    @NotBlank(message = "Kata sandi Operator wajib diisi")
    private String password;

    @NotBlank(message = "Alasan penghapusan wajib diisi")
    @Size(min = 3, max = 500, message = "Alasan penghapusan minimal 3 karakter dan maksimal 500 karakter")
    private String reason;

    private DeleteCascadeMode cascadeMode;

    public DeleteTransactionRequest() {
    }

    public DeleteTransactionRequest(String password, String reason, DeleteCascadeMode cascadeMode) {
        this.password = password;
        this.reason = reason;
        this.cascadeMode = cascadeMode;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public DeleteCascadeMode getCascadeMode() {
        return cascadeMode;
    }

    public void setCascadeMode(DeleteCascadeMode cascadeMode) {
        this.cascadeMode = cascadeMode;
    }
}
