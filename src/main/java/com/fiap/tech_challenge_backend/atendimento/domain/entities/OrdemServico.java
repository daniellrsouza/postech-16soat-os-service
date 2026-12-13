package com.fiap.tech_challenge_backend.atendimento.domain.entities;

import com.fiap.tech_challenge_backend.acesso.domain.entities.Usuario;
import com.fiap.tech_challenge_backend.atendimento.domain.enums.StatusOrdemServico;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.AccessLevel;

import com.fiap.tech_challenge_backend.atendimento.domain.exceptions.OrdemServicoStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrdemServico {

    private Long id;

    @NotNull(message = "O cliente da ordem de servico e obrigatorio")
    private UUID clienteId;

    @NotNull(message = "O veiculo da ordem de servico e obrigatorio")
    private UUID veiculoId;

    private UUID mecanicoId;

    @NotNull(message = "O status da ordem de servico e obrigatorio")
    @Builder.Default
    private StatusOrdemServico status = StatusOrdemServico.RECEBIDA;

    @NotNull(message = "O valor total acumulado e obrigatorio")
    @PositiveOrZero(message = "O valor total acumulado nao pode ser negativo")
    @Builder.Default
    private BigDecimal valorTotalAcumulado = BigDecimal.ZERO;

    @PositiveOrZero(message = "O valor total nao pode ser negativo")
    @Builder.Default
    private BigDecimal valorTotal = BigDecimal.ZERO;

    @NotNull(message = "A data de criacao e obrigatoria")
    private LocalDateTime dataCriacao;

    private LocalDateTime dataInicioExecucao;

    private LocalDateTime dataFinalizacao;

    @NotNull(message = "A flag de urgência é obrigatória")
    @Builder.Default
    @Setter(AccessLevel.NONE)
    private Boolean urgente = false;

    @NotBlank(message = "A queixa do cliente é obrigatória")
    private String queixaCliente;

    private String observacoes;

    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<OsHistoricoStatus> historicoStatus = new ArrayList<>();

    private String motivoCancelamento;

    // ------------------------------------------------------------------
    // Transições conduzidas pela saga (orquestrador no os-service)
    // ------------------------------------------------------------------

    /** Execution aceitou a OS na fila e começou o diagnóstico. */
    public void iniciarDiagnostico() {
        exigirStatus(StatusOrdemServico.RECEBIDA, "iniciar o diagnóstico");
        this.status = StatusOrdemServico.EM_DIAGNOSTICO;
    }

    /** Billing gerou o orçamento INICIAL a partir dos itens do diagnóstico. */
    public void registrarOrcamentoInicial(BigDecimal valorOrcamento) {
        exigirStatus(StatusOrdemServico.EM_DIAGNOSTICO, "registrar o orçamento inicial");
        this.valorTotal = valorOrcamento;
        this.status = StatusOrdemServico.AGUARDANDO_APROVACAO;
    }

    /** Cliente aprovou o orçamento INICIAL; billing aguarda o pagamento no Mercado Pago. */
    public void registrarAprovacaoOrcamento() {
        exigirStatus(StatusOrdemServico.AGUARDANDO_APROVACAO, "aprovar o orçamento");
        this.status = StatusOrdemServico.AGUARDANDO_PAGAMENTO;
    }

    /** Pagamento do orçamento INICIAL confirmado: a OS segue para o reparo. */
    public void registrarPagamentoInicial(BigDecimal valorPago) {
        exigirStatus(StatusOrdemServico.AGUARDANDO_PAGAMENTO, "confirmar o pagamento");
        this.valorTotalAcumulado = this.valorTotalAcumulado.add(valorPago);
        this.status = StatusOrdemServico.EM_EXECUCAO;
        this.dataInicioExecucao = LocalDateTime.now();
    }

    /** Pagamento de um orçamento ADICIONAL confirmado durante o reparo. */
    public void registrarPagamentoAdicional(BigDecimal valorPago) {
        exigirStatus(StatusOrdemServico.EM_EXECUCAO, "confirmar o pagamento de orçamento adicional");
        this.valorTotalAcumulado = this.valorTotalAcumulado.add(valorPago);
        this.valorTotal = this.valorTotal.add(valorPago);
    }

    /** Pagamento estornado como compensação: desconta do valor acumulado. */
    public void registrarEstorno(BigDecimal valorEstornado) {
        this.valorTotalAcumulado = this.valorTotalAcumulado.subtract(valorEstornado).max(BigDecimal.ZERO);
    }

    /** Execution comunicou o fim do reparo. */
    public void finalizar() {
        exigirStatus(StatusOrdemServico.EM_EXECUCAO, "finalizar a OS");
        this.status = StatusOrdemServico.FINALIZADA;
        this.dataFinalizacao = LocalDateTime.now();
    }

    /** Compensação da saga: encerra a OS em qualquer etapa anterior à finalização. */
    public void cancelar(String motivo) {
        if (this.status == StatusOrdemServico.FINALIZADA
                || this.status == StatusOrdemServico.ENTREGUE
                || this.status == StatusOrdemServico.CANCELADA) {
            throw new OrdemServicoStatusException(
                    "Não é permitido cancelar uma OS no status " + this.status);
        }
        this.status = StatusOrdemServico.CANCELADA;
        this.motivoCancelamento = motivo;
    }

    public boolean isEncerrada() {
        return this.status == StatusOrdemServico.ENTREGUE || this.status == StatusOrdemServico.CANCELADA;
    }

    // ------------------------------------------------------------------
    // Operações manuais (funcionário)
    // ------------------------------------------------------------------

    public void definirUrgente(Boolean urgente) {
        if (urgente == null) {
            return;
        }

        if (Boolean.TRUE.equals(urgente)
                && (status == StatusOrdemServico.FINALIZADA || status == StatusOrdemServico.ENTREGUE
                    || status == StatusOrdemServico.CANCELADA)) {
            throw new IllegalArgumentException("Não é permitido marcar como urgente uma OS finalizada, entregue ou cancelada");
        }

        this.urgente = urgente;
    }

    /**
     * Na Fase 4 as transições até FINALIZADA são conduzidas pela saga. Manualmente o
     * funcionário só registra a entrega do veículo (FINALIZADA → ENTREGUE) e, opcionalmente,
     * o mecânico responsável.
     */
    public void alterarStatus(StatusOrdemServico novoStatus, Usuario novoMecanico) {
        if (novoStatus == null) {
            throw new IllegalArgumentException("O novo status da ordem de serviço é obrigatório");
        }

        if (novoStatus != StatusOrdemServico.ENTREGUE) {
            throw new OrdemServicoStatusException(
                    "O status " + novoStatus + " é controlado pela saga; manualmente só é permitido ENTREGUE");
        }

        exigirStatus(StatusOrdemServico.FINALIZADA, "registrar a entrega");
        this.status = novoStatus;
        if (novoMecanico != null) {
            this.mecanicoId = novoMecanico.getId();
        }
    }

    private void exigirStatus(StatusOrdemServico esperado, String acao) {
        if (this.status != esperado) {
            throw new OrdemServicoStatusException(
                    "A OS deve estar no status " + esperado + " para " + acao + ". Status atual: " + this.status);
        }
    }
}
