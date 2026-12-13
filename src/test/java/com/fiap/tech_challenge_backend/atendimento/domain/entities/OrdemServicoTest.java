package com.fiap.tech_challenge_backend.atendimento.domain.entities;

import com.fiap.tech_challenge_backend.acesso.domain.entities.Usuario;
import com.fiap.tech_challenge_backend.atendimento.domain.enums.StatusOrdemServico;
import com.fiap.tech_challenge_backend.atendimento.domain.exceptions.OrdemServicoStatusException;
import com.fiap.tech_challenge_backend.shared.domain.valueobjects.Email;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("OrdemServico - Testes Unitários (Fase 4)")
class OrdemServicoTest {

    private OrdemServico os;
    private Usuario mecanico;

    @BeforeEach
    void setUp() {
        mecanico = Usuario.builder()
                .id(UUID.randomUUID())
                .email(new Email("mecanico@oficina.com"))
                .nome("Carlos Mecânico")
                .build();

        os = OrdemServico.builder()
                .id(1L)
                .clienteId(UUID.randomUUID())
                .veiculoId(UUID.randomUUID())
                .queixaCliente("Carro não liga")
                .dataCriacao(LocalDateTime.now())
                .build();
    }

    private OrdemServico emStatus(StatusOrdemServico status) {
        os.setStatus(status);
        return os;
    }

    @Test
    @DisplayName("OS nova começa RECEBIDA, sem valores e não urgente")
    void deveCriarComPadroes() {
        assertEquals(StatusOrdemServico.RECEBIDA, os.getStatus());
        assertEquals(BigDecimal.ZERO, os.getValorTotal());
        assertEquals(BigDecimal.ZERO, os.getValorTotalAcumulado());
        assertFalse(os.getUrgente());
        assertFalse(os.isEncerrada());
    }

    @Nested
    @DisplayName("Fluxo feliz da saga")
    class FluxoFeliz {

        @Test
        void devePercorrerTodosOsEstados() {
            os.iniciarDiagnostico();
            assertEquals(StatusOrdemServico.EM_DIAGNOSTICO, os.getStatus());

            os.registrarOrcamentoInicial(new BigDecimal("500.00"));
            assertEquals(StatusOrdemServico.AGUARDANDO_APROVACAO, os.getStatus());
            assertEquals(new BigDecimal("500.00"), os.getValorTotal());

            os.registrarAprovacaoOrcamento();
            assertEquals(StatusOrdemServico.AGUARDANDO_PAGAMENTO, os.getStatus());

            os.registrarPagamentoInicial(new BigDecimal("500.00"));
            assertEquals(StatusOrdemServico.EM_EXECUCAO, os.getStatus());
            assertEquals(new BigDecimal("500.00"), os.getValorTotalAcumulado());
            assertNotNull(os.getDataInicioExecucao());

            os.registrarPagamentoAdicional(new BigDecimal("120.00"));
            assertEquals(new BigDecimal("620.00"), os.getValorTotalAcumulado());
            assertEquals(new BigDecimal("620.00"), os.getValorTotal());

            os.finalizar();
            assertEquals(StatusOrdemServico.FINALIZADA, os.getStatus());
            assertNotNull(os.getDataFinalizacao());

            os.alterarStatus(StatusOrdemServico.ENTREGUE, mecanico);
            assertEquals(StatusOrdemServico.ENTREGUE, os.getStatus());
            assertEquals(mecanico.getId(), os.getMecanicoId());
            assertTrue(os.isEncerrada());
        }
    }

    @Nested
    @DisplayName("Transições fora de ordem são recusadas")
    class TransicoesInvalidas {

        @Test
        void naoIniciaDiagnosticoForaDeRecebida() {
            emStatus(StatusOrdemServico.EM_EXECUCAO);
            assertThrows(OrdemServicoStatusException.class, os::iniciarDiagnostico);
        }

        @Test
        void naoRegistraOrcamentoForaDeDiagnostico() {
            assertThrows(OrdemServicoStatusException.class,
                    () -> os.registrarOrcamentoInicial(BigDecimal.TEN));
        }

        @Test
        void naoAprovaForaDeAguardandoAprovacao() {
            assertThrows(OrdemServicoStatusException.class, os::registrarAprovacaoOrcamento);
        }

        @Test
        void naoConfirmaPagamentoForaDeAguardandoPagamento() {
            emStatus(StatusOrdemServico.AGUARDANDO_APROVACAO);
            assertThrows(OrdemServicoStatusException.class,
                    () -> os.registrarPagamentoInicial(BigDecimal.TEN));
        }

        @Test
        void naoConfirmaAdicionalForaDeExecucao() {
            emStatus(StatusOrdemServico.FINALIZADA);
            assertThrows(OrdemServicoStatusException.class,
                    () -> os.registrarPagamentoAdicional(BigDecimal.TEN));
        }

        @Test
        void naoFinalizaForaDeExecucao() {
            assertThrows(OrdemServicoStatusException.class, os::finalizar);
        }
    }

    @Nested
    @DisplayName("Compensação: cancelar e estornar")
    class Compensacao {

        @ParameterizedTest
        @EnumSource(value = StatusOrdemServico.class,
                names = {"RECEBIDA", "EM_DIAGNOSTICO", "AGUARDANDO_APROVACAO", "AGUARDANDO_PAGAMENTO", "EM_EXECUCAO"})
        void cancelaEmQualquerEtapaAntesDaFinalizacao(StatusOrdemServico status) {
            emStatus(status).cancelar("Orçamento recusado");
            assertEquals(StatusOrdemServico.CANCELADA, os.getStatus());
            assertEquals("Orçamento recusado", os.getMotivoCancelamento());
            assertTrue(os.isEncerrada());
        }

        @ParameterizedTest
        @EnumSource(value = StatusOrdemServico.class, names = {"FINALIZADA", "ENTREGUE", "CANCELADA"})
        void naoCancelaOsEncerradaOuFinalizada(StatusOrdemServico status) {
            emStatus(status);
            assertThrows(OrdemServicoStatusException.class, () -> os.cancelar("x"));
        }

        @Test
        void estornoDescontaDoValorPagoSemFicarNegativo() {
            os.setValorTotalAcumulado(new BigDecimal("300.00"));
            os.registrarEstorno(new BigDecimal("100.00"));
            assertEquals(new BigDecimal("200.00"), os.getValorTotalAcumulado());
            os.registrarEstorno(new BigDecimal("999.00"));
            assertEquals(BigDecimal.ZERO.setScale(2), os.getValorTotalAcumulado().setScale(2));
        }
    }

    @Nested
    @DisplayName("Alteração manual de status")
    class AlteracaoManual {

        @Test
        void permiteSomenteEntregaDeOsFinalizada() {
            emStatus(StatusOrdemServico.FINALIZADA).alterarStatus(StatusOrdemServico.ENTREGUE, null);
            assertEquals(StatusOrdemServico.ENTREGUE, os.getStatus());
            assertNull(os.getMecanicoId());
        }

        @Test
        void recusaStatusControladoPelaSaga() {
            assertThrows(OrdemServicoStatusException.class,
                    () -> os.alterarStatus(StatusOrdemServico.EM_EXECUCAO, mecanico));
        }

        @Test
        void recusaEntregaDeOsNaoFinalizada() {
            emStatus(StatusOrdemServico.EM_EXECUCAO);
            assertThrows(OrdemServicoStatusException.class,
                    () -> os.alterarStatus(StatusOrdemServico.ENTREGUE, mecanico));
        }

        @Test
        void recusaStatusNulo() {
            assertThrows(IllegalArgumentException.class, () -> os.alterarStatus(null, mecanico));
        }
    }

    @Nested
    @DisplayName("Urgência")
    class Urgencia {

        @Test
        void defineUrgente() {
            os.definirUrgente(true);
            assertTrue(os.getUrgente());
        }

        @Test
        void ignoraNulo() {
            os.definirUrgente(null);
            assertFalse(os.getUrgente());
        }

        @ParameterizedTest
        @EnumSource(value = StatusOrdemServico.class, names = {"FINALIZADA", "ENTREGUE", "CANCELADA"})
        void naoMarcaUrgenteOsEncerrada(StatusOrdemServico status) {
            emStatus(status);
            assertThrows(IllegalArgumentException.class, () -> os.definirUrgente(true));
        }

        @Test
        void permiteDesmarcarUrgenteEmOsFinalizada() {
            emStatus(StatusOrdemServico.FINALIZADA).definirUrgente(false);
            assertFalse(os.getUrgente());
        }
    }
}
