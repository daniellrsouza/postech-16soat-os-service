package com.fiap.tech_challenge_backend.atendimento.application.dto.saga;

/** Nomes dos comandos e eventos da saga (contratos em SAGA_CONTRATOS.md). */
public final class TiposMensagemSaga {

    private TiposMensagemSaga() {
    }

    // Comandos para o execution-service
    public static final String INICIAR_DIAGNOSTICO = "IniciarDiagnostico";
    public static final String EXECUTAR_REPARO = "ExecutarReparo";
    public static final String RESPONDER_ORCAMENTO_ADICIONAL = "ResponderOrcamentoAdicional";
    public static final String CANCELAR_EXECUCAO = "CancelarExecucao";

    // Comandos para o billing-service
    public static final String GERAR_ORCAMENTO = "GerarOrcamento";
    public static final String CANCELAR_ORCAMENTO = "CancelarOrcamento";
    public static final String ESTORNAR_PAGAMENTOS = "EstornarPagamentos";

    // Eventos do execution-service
    public static final String DIAGNOSTICO_INICIADO = "DiagnosticoIniciado";
    public static final String DIAGNOSTICO_CONCLUIDO = "DiagnosticoConcluido";
    public static final String REPARO_INICIADO = "ReparoIniciado";
    public static final String ORCAMENTO_ADICIONAL_SOLICITADO = "OrcamentoAdicionalSolicitado";
    public static final String REPARO_CONCLUIDO = "ReparoConcluido";
    public static final String REPARO_FALHOU = "ReparoFalhou";
    public static final String EXECUCAO_CANCELADA = "ExecucaoCancelada";

    // Eventos do billing-service
    public static final String ORCAMENTO_GERADO = "OrcamentoGerado";
    public static final String ORCAMENTO_APROVADO = "OrcamentoAprovado";
    public static final String ORCAMENTO_RECUSADO = "OrcamentoRecusado";
    public static final String PAGAMENTO_CONFIRMADO = "PagamentoConfirmado";
    public static final String PAGAMENTO_RECUSADO = "PagamentoRecusado";
    public static final String PAGAMENTOS_ESTORNADOS = "PagamentosEstornados";
    public static final String ORCAMENTO_CANCELADO = "OrcamentoCancelado";
}
