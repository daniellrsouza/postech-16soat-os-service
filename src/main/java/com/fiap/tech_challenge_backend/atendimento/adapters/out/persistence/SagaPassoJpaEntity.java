package com.fiap.tech_challenge_backend.atendimento.adapters.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity(name = "SagaPasso")
@Table(name = "saga_passos")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SagaPassoJpaEntity {

    @Id
    private UUID id;

    @Column(name = "saga_id", nullable = false)
    private UUID sagaId;

    @Column(name = "tipo_mensagem", nullable = false, length = 60)
    private String tipoMensagem;

    @Column(name = "direcao", nullable = false, length = 10)
    private String direcao;

    @Column(name = "detalhe", columnDefinition = "TEXT")
    private String detalhe;

    @Column(name = "registrado_em", nullable = false)
    private LocalDateTime registradoEm;
}
