package com.fiap.tech_challenge_backend.atendimento.adapters.in.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.MensagemSaga;
import com.fiap.tech_challenge_backend.atendimento.application.ports.in.ProcessarEventoSagaUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("SagaEventosListener")
class SagaEventosListenerTest {

    private final ProcessarEventoSagaUseCase useCase = mock(ProcessarEventoSagaUseCase.class);
    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final SagaEventosListener listener = new SagaEventosListener(useCase, mapper);

    @Test
    @DisplayName("converte o JSON e chama o caso de uso com o correlationId no MDC")
    void processaEvento() throws Exception {
        doAnswer(inv -> {
            assertThat(MDC.get("correlationId")).isEqualTo("c-1");
            return null;
        }).when(useCase).processar(any());

        listener.receber("""
                {"messageId":"m1","tipo":"DiagnosticoConcluido","osId":10,"correlationId":"c-1",
                 "ocorridoEm":"2026-12-13T10:00:00Z","dados":{"itens":[]}}
                """);

        ArgumentCaptor<MensagemSaga> captor = ArgumentCaptor.forClass(MensagemSaga.class);
        verify(useCase).processar(captor.capture());
        assertThat(captor.getValue().tipo()).isEqualTo("DiagnosticoConcluido");
        assertThat(captor.getValue().osId()).isEqualTo(10L);
        assertThat(MDC.get("correlationId")).isNull();
    }

    @Test
    @DisplayName("sem correlationId não mexe no MDC")
    void semCorrelation() throws Exception {
        listener.receber("{\"messageId\":\"m2\",\"tipo\":\"ReparoIniciado\",\"osId\":1}");
        verify(useCase).processar(any());
    }

    @Test
    @DisplayName("JSON inválido lança erro para a mensagem voltar à fila")
    void jsonInvalido() {
        assertThatThrownBy(() -> listener.receber("nao-e-json")).isInstanceOf(Exception.class);
        verifyNoInteractions(useCase);
    }
}
