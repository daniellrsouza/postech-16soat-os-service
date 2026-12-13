package com.fiap.tech_challenge_backend.atendimento.application.dto;

import com.fiap.tech_challenge_backend.acesso.domain.entities.Usuario;
import com.fiap.tech_challenge_backend.atendimento.domain.entities.OrdemServico;
import com.fiap.tech_challenge_backend.atendimento.domain.enums.StatusOrdemServico;
import com.fiap.tech_challenge_backend.cadastro.domain.entities.Cliente;
import com.fiap.tech_challenge_backend.cadastro.domain.entities.Veiculo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;


public record OrdemServicoResponseDTO(
        Long id,
        ClienteInfoDTO cliente,
        VeiculoInfoDTO veiculo,
        UUID mecanicoId,
        String mecanicoNome,
        StatusOrdemServico status,
        BigDecimal valorTotal,
        BigDecimal valorPago,
        String queixaCliente,
        String observacoes,
        LocalDateTime dataCriacao,
        LocalDateTime dataInicioExecucao,
        LocalDateTime dataFinalizacao,
        Boolean urgente,
        String motivoCancelamento
) {
    /**
     * Na Fase 4 os orçamentos ficam no billing-service; a OS guarda só o valor orçado
     * ({@code valorTotal}) e o valor efetivamente pago ({@code valorPago}).
     *
     * @param cliente      cliente da OS, já resolvido pelo chamador.
     * @param clienteEmail e-mail do usuário associado ao cliente, já resolvido pelo chamador.
     * @param veiculo      veículo da OS, já resolvido pelo chamador.
     * @param mecanico     mecânico da OS (opcional).
     */
    public static OrdemServicoResponseDTO from(OrdemServico os,
                                                Cliente cliente,
                                                String clienteEmail,
                                                Veiculo veiculo,
                                                Usuario mecanico) {
        return new OrdemServicoResponseDTO(
                os.getId(),
                ClienteInfoDTO.from(cliente, clienteEmail),
                VeiculoInfoDTO.from(veiculo),
                mecanico != null ? mecanico.getId() : null,
                mecanico != null ? mecanico.getNome() : null,
                os.getStatus(),
                os.getValorTotal(),
                os.getValorTotalAcumulado(),
                os.getQueixaCliente(),
                os.getObservacoes(),
                os.getDataCriacao(),
                os.getDataInicioExecucao(),
                os.getDataFinalizacao(),
                os.getUrgente(),
                os.getMotivoCancelamento()
        );
    }
}
