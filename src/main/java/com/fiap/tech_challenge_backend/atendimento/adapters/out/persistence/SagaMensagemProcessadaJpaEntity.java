package com.fiap.tech_challenge_backend.atendimento.adapters.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity(name = "SagaMensagemProcessada")
@Table(name = "saga_mensagens_processadas")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SagaMensagemProcessadaJpaEntity {

    @Id
    @Column(name = "message_id", length = 64)
    private String messageId;

    @Column(name = "processada_em", nullable = false)
    private LocalDateTime processadaEm;
}
