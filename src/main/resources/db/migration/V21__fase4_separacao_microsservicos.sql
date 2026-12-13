-- V21__fase4_separacao_microsservicos.sql
-- Fase 4: o os-service passa a ter banco próprio. Orçamentos (billing-service), catálogo de
-- serviços, peças e estoque (execution-service) saem deste banco. O histórico de migrations
-- da Fase 3 é mantido para preservar o seed; esta migration remove o que não pertence mais
-- ao contexto de Ordem de Serviço e prepara os novos estados da saga.
-- Contexto: atendimento

DROP TABLE IF EXISTS os_pecas;
DROP TABLE IF EXISTS os_servicos;
DROP TABLE IF EXISTS os_orcamentos;
DROP TABLE IF EXISTS movimentacoes_estoque CASCADE;
DROP TABLE IF EXISTS estoque_itens CASCADE;
DROP TABLE IF EXISTS peca_insumo CASCADE;
DROP TABLE IF EXISTS servico_catalogo CASCADE;
DROP SEQUENCE IF EXISTS seq_orcamento_id;

ALTER TABLE ordens_servico
    ADD COLUMN IF NOT EXISTS motivo_cancelamento TEXT NULL;

COMMENT ON COLUMN ordens_servico.motivo_cancelamento IS
    'Motivo registrado quando a saga cancela a OS (compensação)';

ALTER TABLE ordens_servico DROP CONSTRAINT IF EXISTS ck_ordem_servico_status;
ALTER TABLE ordens_servico ADD CONSTRAINT ck_ordem_servico_status CHECK (
    status IN ('RECEBIDA', 'EM_DIAGNOSTICO', 'AGUARDANDO_APROVACAO', 'AGUARDANDO_PAGAMENTO',
               'EM_EXECUCAO', 'FINALIZADA', 'ENTREGUE', 'CANCELADA')
);

ALTER TABLE os_historico_status DROP CONSTRAINT IF EXISTS ck_os_historico_status_origem;
ALTER TABLE os_historico_status ADD CONSTRAINT ck_os_historico_status_origem CHECK (
    status_origem IS NULL OR status_origem IN (
        'RECEBIDA', 'EM_DIAGNOSTICO', 'AGUARDANDO_APROVACAO', 'AGUARDANDO_PAGAMENTO',
        'EM_EXECUCAO', 'FINALIZADA', 'ENTREGUE', 'CANCELADA')
);

ALTER TABLE os_historico_status DROP CONSTRAINT IF EXISTS ck_os_historico_status_destino;
ALTER TABLE os_historico_status ADD CONSTRAINT ck_os_historico_status_destino CHECK (
    status_destino IN (
        'RECEBIDA', 'EM_DIAGNOSTICO', 'AGUARDANDO_APROVACAO', 'AGUARDANDO_PAGAMENTO',
        'EM_EXECUCAO', 'FINALIZADA', 'ENTREGUE', 'CANCELADA')
);
