#!/bin/bash
# Cria a topologia da saga no LocalStack (SAGA_CONTRATOS.md). Roda em /etc/localstack/init/ready.d.
# Na AWS a mesma topologia é criada pelo Terraform.
set -euo pipefail
REGIAO=${AWS_DEFAULT_REGION:-us-east-1}
CONTA=000000000000

fila_com_dlq() {
  local nome=$1
  awslocal sqs create-queue --queue-name "${nome}-dlq" >/dev/null
  local dlq_arn="arn:aws:sqs:${REGIAO}:${CONTA}:${nome}-dlq"
  awslocal sqs create-queue --queue-name "$nome" \
    --attributes "{\"RedrivePolicy\":\"{\\\"deadLetterTargetArn\\\":\\\"${dlq_arn}\\\",\\\"maxReceiveCount\\\":\\\"5\\\"}\"}" >/dev/null
  echo "fila ${nome} (+dlq)"
}

fila_com_dlq execution-commands
fila_com_dlq billing-commands
fila_com_dlq os-saga-events

FILA_EVENTOS_ARN="arn:aws:sqs:${REGIAO}:${CONTA}:os-saga-events"
for topico in execution-events billing-events; do
  arn=$(awslocal sns create-topic --name "$topico" --query TopicArn --output text)
  awslocal sns subscribe --topic-arn "$arn" --protocol sqs --notification-endpoint "$FILA_EVENTOS_ARN" \
    --attributes RawMessageDelivery=true >/dev/null
  echo "tópico ${topico} -> os-saga-events (raw)"
done
echo "topologia da saga pronta"
