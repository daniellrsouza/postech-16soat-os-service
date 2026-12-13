package com.fiap.tech_challenge_backend.atendimento.adapters.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SagaPassoRepository extends JpaRepository<SagaPassoJpaEntity, UUID> {

    List<SagaPassoJpaEntity> findBySagaIdOrderByRegistradoEmAsc(UUID sagaId);
}
