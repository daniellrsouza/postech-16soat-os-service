package com.fiap.tech_challenge_backend.atendimento.adapters.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SagaMensagemProcessadaRepository extends JpaRepository<SagaMensagemProcessadaJpaEntity, String> {

    /** Insere o messageId se ainda não existir; devolve 1 se inseriu, 0 se já existia. */
    @Modifying
    @Query(value = """
            INSERT INTO saga_mensagens_processadas (message_id, processada_em)
            VALUES (:messageId, CURRENT_TIMESTAMP)
            ON CONFLICT (message_id) DO NOTHING
            """, nativeQuery = true)
    int inserirSeNova(@Param("messageId") String messageId);
}
