-- V22__saga_ordem_servico.sql
-- Fase 4: estado da saga orquestrada (ADR-013), log de passos e idempotência das mensagens.
-- Contexto: atendimento

CREATE TABLE IF NOT EXISTS saga_ordem_servico (
    id UUID PRIMARY KEY,
    ordem_servico_id BIGINT NOT NULL UNIQUE,
    etapa VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    correlation_id VARCHAR(128) NULL,
    criada_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    atualizada_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_saga_ordem_servico FOREIGN KEY (ordem_servico_id)
        REFERENCES ordens_servico(id) ON DELETE CASCADE,
    CONSTRAINT ck_saga_etapa CHECK (etapa IN ('DIAGNOSTICO', 'ORCAMENTO', 'PAGAMENTO', 'REPARO', 'ENCERRADA')),
    CONSTRAINT ck_saga_status CHECK (status IN ('ATIVA', 'CONCLUIDA', 'COMPENSANDO', 'COMPENSADA'))
);

CREATE TABLE IF NOT EXISTS saga_passos (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    saga_id UUID NOT NULL,
    tipo_mensagem VARCHAR(60) NOT NULL,
    direcao VARCHAR(10) NOT NULL,
    detalhe TEXT NULL,
    registrado_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_saga_passos_saga FOREIGN KEY (saga_id)
        REFERENCES saga_ordem_servico(id) ON DELETE CASCADE,
    CONSTRAINT ck_saga_passos_direcao CHECK (direcao IN ('ENVIADO', 'RECEBIDO', 'IGNORADO'))
);

CREATE INDEX IF NOT EXISTS idx_saga_passos_saga_registro ON saga_passos (saga_id, registrado_em);

CREATE TABLE IF NOT EXISTS saga_mensagens_processadas (
    message_id VARCHAR(64) PRIMARY KEY,
    processada_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE saga_ordem_servico IS 'Estado da saga orquestrada de cada OS (uma por OS)';
COMMENT ON TABLE saga_passos IS 'Log das mensagens enviadas e recebidas pelo orquestrador';
COMMENT ON TABLE saga_mensagens_processadas IS 'messageIds já processados (entrega SQS é at-least-once)';
