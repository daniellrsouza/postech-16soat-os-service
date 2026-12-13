package com.fiap.tech_challenge_backend.atendimento.adapters.in.web;

import com.fiap.tech_challenge_backend.atendimento.adapters.in.web.constants.AtendimentoApiPaths;
import com.fiap.tech_challenge_backend.atendimento.application.dto.CancelarOrdemServicoRequestDTO;
import com.fiap.tech_challenge_backend.atendimento.application.dto.OrdemServicoResponseDTO;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.SagaResponseDTO;
import com.fiap.tech_challenge_backend.atendimento.application.ports.in.GerenciarSagaUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(AtendimentoApiPaths.OS_BASE)
@Tag(name = "Atendimento - Saga da OS", description = "Acompanhamento da saga e cancelamento com compensação")
@SecurityRequirement(name = "bearerAuth")
public class SagaOrdemServicoController {

    private final GerenciarSagaUseCase gerenciarSaga;

    public SagaOrdemServicoController(GerenciarSagaUseCase gerenciarSaga) {
        this.gerenciarSaga = gerenciarSaga;
    }

    @GetMapping(AtendimentoApiPaths.SAGA)
    @PreAuthorize("hasAnyRole('ADMIN', 'FUNCIONARIO')")
    @Operation(summary = "Consultar a saga da OS: etapa, status e log de mensagens enviadas e recebidas")
    public SagaResponseDTO consultar(@RequestParam Long id) {
        return gerenciarSaga.consultar(id);
    }

    @PostMapping(AtendimentoApiPaths.CANCELAR_OS)
    @PreAuthorize("hasAnyRole('ADMIN', 'FUNCIONARIO')")
    @Operation(summary = "Cancelar a OS e disparar as compensações da saga (estorno, liberação de peças)")
    public OrdemServicoResponseDTO cancelar(@RequestParam Long id,
                                            @Valid @RequestBody(required = false) CancelarOrdemServicoRequestDTO request,
                                            @AuthenticationPrincipal Jwt jwt) {
        return gerenciarSaga.cancelar(id, request != null ? request.motivo() : null,
                jwt != null ? jwt.getSubject() : null);
    }
}
