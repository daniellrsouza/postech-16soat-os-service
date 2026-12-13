package com.fiap.tech_challenge_backend.atendimento.application.dto;

import jakarta.validation.constraints.Size;

public record CancelarOrdemServicoRequestDTO(
        @Size(max = 500, message = "O motivo deve ter no máximo 500 caracteres")
        String motivo
) {
}
