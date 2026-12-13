package com.fiap.tech_challenge_backend.atendimento.domain.saga;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SagaOrdemServico")
class SagaOrdemServicoTest {

    @Test
    @DisplayName("começa ativa no diagnóstico")
    void iniciar() {
        SagaOrdemServico saga = SagaOrdemServico.iniciar(1L, "c");
        assertThat(saga.getId()).isNotNull();
        assertThat(saga.getEtapa()).isEqualTo(EtapaSaga.DIAGNOSTICO);
        assertThat(saga.isAtiva()).isTrue();
        assertThat(saga.getCorrelationId()).isEqualTo("c");
    }

    @Test
    @DisplayName("avança e conclui")
    void avancarEConcluir() {
        SagaOrdemServico saga = SagaOrdemServico.iniciar(1L, null);
        saga.avancarPara(EtapaSaga.PAGAMENTO);
        assertThat(saga.getEtapa()).isEqualTo(EtapaSaga.PAGAMENTO);
        saga.concluir();
        assertThat(saga.getStatus()).isEqualTo(StatusSaga.CONCLUIDA);
        assertThat(saga.getEtapa()).isEqualTo(EtapaSaga.ENCERRADA);
        assertThat(saga.isAtiva()).isFalse();
    }

    @Test
    @DisplayName("compensação imediata ou aguardando confirmação")
    void compensar() {
        SagaOrdemServico imediata = SagaOrdemServico.iniciar(1L, null);
        imediata.compensar(false);
        assertThat(imediata.getStatus()).isEqualTo(StatusSaga.COMPENSADA);

        SagaOrdemServico aguardando = SagaOrdemServico.iniciar(2L, null);
        aguardando.compensar(true);
        assertThat(aguardando.getStatus()).isEqualTo(StatusSaga.COMPENSANDO);
        aguardando.concluirCompensacao();
        assertThat(aguardando.getStatus()).isEqualTo(StatusSaga.COMPENSADA);
        assertThat(aguardando.getEtapa()).isEqualTo(EtapaSaga.ENCERRADA);
    }
}
