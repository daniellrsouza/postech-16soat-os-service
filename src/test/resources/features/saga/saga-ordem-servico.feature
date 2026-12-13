# language: pt
Funcionalidade: Saga orquestrada da ordem de serviço
  Como oficina
  Quero que o os-service coordene diagnóstico, orçamento, pagamento e reparo
  Para que a OS avance sozinha e seja compensada quando algo falhar

  Contexto:
    Dado um cliente cadastrado com CPF "39053344705" e veículo de placa "SAG1A23"
    E uma OS aberta para esse cliente com a queixa "Barulho na suspensão"

  Cenário: Fluxo completo até a OS finalizada
    Então o comando "IniciarDiagnostico" foi enviado ao "EXECUTION"
    E a saga está na etapa "DIAGNOSTICO" com status "ATIVA"
    Quando chega o evento "DiagnosticoIniciado"
    Então a OS está com status "EM_DIAGNOSTICO"
    Quando chega o evento "DiagnosticoConcluido"
    Então o comando "GerarOrcamento" foi enviado ao "BILLING"
    Quando chega o evento "OrcamentoGerado" com:
      | tipo        | INICIAL |
      | orcamentoId | 1       |
      | valorTotal  | 350.00  |
    Então a OS está com status "AGUARDANDO_APROVACAO"
    Quando chega o evento "OrcamentoAprovado" com:
      | tipo        | INICIAL |
      | orcamentoId | 1       |
    Então a OS está com status "AGUARDANDO_PAGAMENTO"
    Quando chega o evento "PagamentoConfirmado" com:
      | tipo        | INICIAL |
      | orcamentoId | 1       |
      | valor       | 350.00  |
    Então a OS está com status "EM_EXECUCAO"
    E o comando "ExecutarReparo" foi enviado ao "EXECUTION"
    Quando chega o evento "ReparoIniciado"
    E chega o evento "ReparoConcluido"
    Então a OS está com status "FINALIZADA"
    E o valor pago da OS é "350.00"
    E a saga está na etapa "ENCERRADA" com status "CONCLUIDA"

  Cenário: Orçamento adicional recusado não cancela a OS
    Dado que a OS já está em execução com pagamento de "200.00"
    Quando chega o evento "OrcamentoAdicionalSolicitado"
    Então o comando "GerarOrcamento" foi enviado ao "BILLING"
    Quando chega o evento "OrcamentoRecusado" com:
      | tipo        | ADICIONAL |
      | orcamentoId | 2         |
    Então o comando "ResponderOrcamentoAdicional" foi enviado ao "EXECUTION"
    E a OS está com status "EM_EXECUCAO"
    E a saga está na etapa "REPARO" com status "ATIVA"

  Cenário: Orçamento inicial recusado cancela a OS
    Dado que o diagnóstico terminou e o orçamento de "300.00" foi gerado
    Quando chega o evento "OrcamentoRecusado" com:
      | tipo        | INICIAL |
      | orcamentoId | 1       |
    Então a OS está com status "CANCELADA"
    E o comando "CancelarExecucao" foi enviado ao "EXECUTION"
    E a saga está na etapa "ENCERRADA" com status "COMPENSADA"

  Cenário: Falha no reparo estorna o pagamento
    Dado que a OS já está em execução com pagamento de "200.00"
    Quando chega o evento "ReparoFalhou" com:
      | motivo | Peça indisponível no estoque |
    Então a OS está com status "CANCELADA"
    E o comando "CancelarExecucao" foi enviado ao "EXECUTION"
    E o comando "EstornarPagamentos" foi enviado ao "BILLING"
    E a saga está na etapa "ENCERRADA" com status "COMPENSANDO"
    Quando chega o evento "PagamentosEstornados" com:
      | valor | 200.00 |
    Então a saga está na etapa "ENCERRADA" com status "COMPENSADA"
    E o valor pago da OS é "0.00"

  Cenário: Cancelamento manual pelo atendente durante o reparo
    Dado que a OS já está em execução com pagamento de "200.00"
    Quando o atendente cancela a OS com o motivo "Cliente desistiu"
    Então a OS está com status "CANCELADA"
    E o comando "EstornarPagamentos" foi enviado ao "BILLING"

  Cenário: Evento repetido é processado uma vez só
    Quando chega o evento "DiagnosticoIniciado" com o id "msg-duplicada-1"
    E chega o evento "DiagnosticoIniciado" com o id "msg-duplicada-1"
    Então a OS está com status "EM_DIAGNOSTICO"
    E o log da saga tem 1 passo "RECEBIDO" do tipo "DiagnosticoIniciado"
