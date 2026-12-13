package com.fiap.tech_challenge_backend.atendimento.application.dto.saga;

import com.fiap.tech_challenge_backend.atendimento.domain.saga.SagaOrdemServico;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Envelope comum a comandos e eventos da saga (ver SAGA_CONTRATOS.md).
 * {@code dados} é livre por tipo de mensagem e lido pelos helpers abaixo.
 */
public record MensagemSaga(
        String messageId,
        String tipo,
        UUID sagaId,
        Long osId,
        String correlationId,
        Instant ocorridoEm,
        Map<String, Object> dados
) {

    public static MensagemSaga comando(String tipo, SagaOrdemServico saga, Map<String, Object> dados) {
        return new MensagemSaga(UUID.randomUUID().toString(), tipo, saga.getId(), saga.getOrdemServicoId(),
                saga.getCorrelationId(), Instant.now(), dados != null ? dados : Map.of());
    }

    public Map<String, Object> dados() {
        return dados != null ? dados : Map.of();
    }

    public String texto(String chave) {
        Object valor = dados().get(chave);
        return valor != null ? valor.toString() : null;
    }

    public BigDecimal valor(String chave) {
        Object valor = dados().get(chave);
        if (valor == null) {
            return BigDecimal.ZERO;
        }
        return valor instanceof BigDecimal b ? b : new BigDecimal(valor.toString());
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> itens() {
        Object valor = dados().get("itens");
        return valor instanceof List<?> lista ? (List<Map<String, Object>>) lista : List.of();
    }

    public boolean isOrcamentoAdicional() {
        return "ADICIONAL".equals(texto("tipo"));
    }
}
