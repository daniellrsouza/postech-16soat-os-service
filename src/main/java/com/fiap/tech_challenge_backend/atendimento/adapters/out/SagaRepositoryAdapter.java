package com.fiap.tech_challenge_backend.atendimento.adapters.out;

import com.fiap.tech_challenge_backend.atendimento.adapters.out.persistence.SagaMensagemProcessadaRepository;
import com.fiap.tech_challenge_backend.atendimento.adapters.out.persistence.SagaOrdemServicoJpaEntity;
import com.fiap.tech_challenge_backend.atendimento.adapters.out.persistence.SagaOrdemServicoRepository;
import com.fiap.tech_challenge_backend.atendimento.adapters.out.persistence.SagaPassoJpaEntity;
import com.fiap.tech_challenge_backend.atendimento.adapters.out.persistence.SagaPassoRepository;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.PassoSagaDTO;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.SagaRepositoryPort;
import com.fiap.tech_challenge_backend.atendimento.domain.saga.SagaOrdemServico;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class SagaRepositoryAdapter implements SagaRepositoryPort {

    private final SagaOrdemServicoRepository sagaRepository;
    private final SagaPassoRepository passoRepository;
    private final SagaMensagemProcessadaRepository mensagemRepository;

    public SagaRepositoryAdapter(SagaOrdemServicoRepository sagaRepository,
                                 SagaPassoRepository passoRepository,
                                 SagaMensagemProcessadaRepository mensagemRepository) {
        this.sagaRepository = sagaRepository;
        this.passoRepository = passoRepository;
        this.mensagemRepository = mensagemRepository;
    }

    @Override
    public SagaOrdemServico salvar(SagaOrdemServico saga) {
        return toDomain(sagaRepository.save(toEntity(saga)));
    }

    @Override
    public Optional<SagaOrdemServico> buscarPorId(UUID sagaId) {
        return sagaRepository.findById(sagaId).map(SagaRepositoryAdapter::toDomain);
    }

    @Override
    public Optional<SagaOrdemServico> buscarPorOrdemServicoId(Long ordemServicoId) {
        return sagaRepository.findByOrdemServicoId(ordemServicoId).map(SagaRepositoryAdapter::toDomain);
    }

    @Override
    public void registrarPasso(UUID sagaId, String tipoMensagem, String direcao, String detalhe) {
        passoRepository.save(SagaPassoJpaEntity.builder()
                .id(UUID.randomUUID())
                .sagaId(sagaId)
                .tipoMensagem(tipoMensagem)
                .direcao(direcao)
                .detalhe(detalhe)
                .registradoEm(LocalDateTime.now())
                .build());
    }

    @Override
    public List<PassoSagaDTO> listarPassos(UUID sagaId) {
        return passoRepository.findBySagaIdOrderByRegistradoEmAsc(sagaId).stream()
                .map(p -> new PassoSagaDTO(p.getTipoMensagem(), p.getDirecao(), p.getDetalhe(), p.getRegistradoEm()))
                .toList();
    }

    @Override
    @Transactional
    public boolean registrarMensagemSeNova(String messageId) {
        return mensagemRepository.inserirSeNova(messageId) > 0;
    }

    static SagaOrdemServicoJpaEntity toEntity(SagaOrdemServico saga) {
        return SagaOrdemServicoJpaEntity.builder()
                .id(saga.getId())
                .ordemServicoId(saga.getOrdemServicoId())
                .etapa(saga.getEtapa())
                .status(saga.getStatus())
                .correlationId(saga.getCorrelationId())
                .criadaEm(saga.getCriadaEm())
                .atualizadaEm(saga.getAtualizadaEm())
                .build();
    }

    static SagaOrdemServico toDomain(SagaOrdemServicoJpaEntity e) {
        return SagaOrdemServico.builder()
                .id(e.getId())
                .ordemServicoId(e.getOrdemServicoId())
                .etapa(e.getEtapa())
                .status(e.getStatus())
                .correlationId(e.getCorrelationId())
                .criadaEm(e.getCriadaEm())
                .atualizadaEm(e.getAtualizadaEm())
                .build();
    }
}
