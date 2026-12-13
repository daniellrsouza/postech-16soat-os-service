package com.fiap.tech_challenge_backend.atendimento.adapters.out.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.MensagemSaga;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.DestinoComandoSaga;
import io.awspring.cloud.sqs.operations.SqsSendOptions;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("SqsComandoSagaPublisher")
class SqsComandoSagaPublisherTest {

    private final SqsTemplate template = mock(SqsTemplate.class);
    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    private MensagemSaga comando(String correlationId) {
        return new MensagemSaga("m1", "GerarOrcamento", UUID.randomUUID(), 1L, correlationId, Instant.now(), Map.of());
    }

    @SuppressWarnings("unchecked")
    private SqsSendOptions<Object> aplicar(Consumer<SqsSendOptions<Object>> consumer) {
        SqsSendOptions<Object> opts = mock(SqsSendOptions.class, RETURNS_SELF);
        consumer.accept(opts);
        return opts;
    }

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("envia JSON para a fila do billing com tipo e correlationId")
    void enviaParaBilling() {
        new SqsComandoSagaPublisher(template, mapper, "exec-q", "bill-q").enviar(DestinoComandoSaga.BILLING, comando("c1"));

        ArgumentCaptor<Consumer<SqsSendOptions<Object>>> captor = ArgumentCaptor.forClass(Consumer.class);
        verify(template).send(captor.capture());
        SqsSendOptions<Object> opts = aplicar(captor.getValue());
        verify(opts).queue("bill-q");
        verify(opts).header("tipo", "GerarOrcamento");
        verify(opts).header("correlationId", "c1");
    }

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("envia para a fila do execution sem correlationId")
    void enviaParaExecution() {
        new SqsComandoSagaPublisher(template, mapper, "exec-q", "bill-q").enviar(DestinoComandoSaga.EXECUTION, comando(null));

        ArgumentCaptor<Consumer<SqsSendOptions<Object>>> captor = ArgumentCaptor.forClass(Consumer.class);
        verify(template).send(captor.capture());
        SqsSendOptions<Object> opts = aplicar(captor.getValue());
        verify(opts).queue("exec-q");
        verify(opts, never()).header(eq("correlationId"), any());
    }

    @Test
    @DisplayName("falha de serialização vira IllegalStateException")
    void falhaSerializacao() throws Exception {
        ObjectMapper quebrado = mock(ObjectMapper.class);
        when(quebrado.writeValueAsString(any())).thenThrow(new JsonProcessingException("x") { });
        SqsComandoSagaPublisher publisher = new SqsComandoSagaPublisher(template, quebrado, "e", "b");

        assertThatThrownBy(() -> publisher.enviar(DestinoComandoSaga.BILLING, comando(null)))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(template);
    }

    private static <T> T eq(T v) {
        return org.mockito.ArgumentMatchers.eq(v);
    }
}
