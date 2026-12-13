package com.fiap.tech_challenge_backend.atendimento.adapters.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SagaOrdemServicoRepository extends JpaRepository<SagaOrdemServicoJpaEntity, UUID> {

    Optional<SagaOrdemServicoJpaEntity> findByOrdemServicoId(Long ordemServicoId);
}
