package com.fiap.tech_challenge_backend.atendimento.application.dto.saga;

import java.time.LocalDateTime;

/** Uma linha do log da saga: mensagem enviada ou recebida pelo orquestrador. */
public record PassoSagaDTO(String tipoMensagem, String direcao, String detalhe, LocalDateTime registradoEm) {
}
