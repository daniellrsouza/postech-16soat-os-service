package com.fiap.tech_challenge_backend.acompanhamento.application.dto;

import com.fiap.tech_challenge_backend.atendimento.domain.entities.OrdemServico;
import com.fiap.tech_challenge_backend.atendimento.domain.enums.StatusOrdemServico;
import com.fiap.tech_challenge_backend.cadastro.domain.entities.Veiculo;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AcompanhamentoOsResponseDTO(
        Long id,
        StatusOrdemServico status,
        String descricaoStatus,
        String veiculoPlaca,
        String veiculoModelo,
        String mecanicoNome,
        BigDecimal valorTotal,
        BigDecimal valorPago,
        LocalDateTime dataCriacao,
        LocalDateTime dataInicioExecucao,
        LocalDateTime dataFinalizacao
) {

    /**
     * Na Fase 4 os itens do diagnóstico ficam no execution-service e os orçamentos no
     * billing-service; aqui o cliente acompanha status e valores da OS.
     *
     * @param veiculo      veículo da OS, já resolvido pelo chamador.
     * @param mecanicoNome nome do mecânico da OS (opcional), já resolvido pelo chamador.
     */
    public static AcompanhamentoOsResponseDTO from(OrdemServico os,
                                                    Veiculo veiculo,
                                                    String mecanicoNome) {
        return new AcompanhamentoOsResponseDTO(
                os.getId(),
                os.getStatus(),
                descreverStatus(os.getStatus()),
                veiculo.getPlaca().valor(),
                veiculo.getModelo(),
                mecanicoNome,
                os.getValorTotal(),
                os.getValorTotalAcumulado(),
                os.getDataCriacao(),
                os.getDataInicioExecucao(),
                os.getDataFinalizacao()
        );
    }

    private static String descreverStatus(StatusOrdemServico status) {
        return switch (status) {
            case RECEBIDA             -> "Recebida - aguardando diagnostico";
            case EM_DIAGNOSTICO       -> "Em diagnostico";
            case AGUARDANDO_APROVACAO -> "Aguardando aprovacao do orcamento";
            case AGUARDANDO_PAGAMENTO -> "Aguardando confirmacao do pagamento";
            case EM_EXECUCAO          -> "Em execucao";
            case FINALIZADA           -> "Finalizada - aguardando retirada";
            case ENTREGUE             -> "Entregue";
            case CANCELADA            -> "Cancelada";
        };
    }
}
