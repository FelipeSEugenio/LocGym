# 10 — Deploy da demonstração pública

O LocGym roda localmente com um comando (`docker compose up`). Este guia leva a mesma demonstração para a internet, com HTTPS. **Nada aqui foi publicado ainda.** Contratar servidor, domínio e serviços gerenciados é decisão (e custo) do dono do projeto.

## O que está pronto no repositório

| Peça | Onde | O que faz |
|---|---|---|
| Sobreposição de produção | `docker-compose.prod.yml` | Fecha as portas de Postgres, Kafka, backend e frontend; só o **Caddy** fica exposto (80/443). Exige os segredos: sem eles, `docker compose` nem começa. |
| HTTPS automático | `deploy/Caddyfile` | Certificado Let's Encrypt para `DOMINIO`, HSTS, gzip/zstd e cabeçalhos de segurança (a câmera continua liberada para a tela Recepção). |
| Perfil `prod` | `application-prod.yml` + `SegredosDeProducao` | O backend não sobe sem `JWT_CHAVE_PRIVADA`, `CHECKIN_CHAVE_QR` e `GATEWAY_SEGREDO_WEBHOOK`, nem com a senha padrão do papel do banco. Swagger desligado. |
| Kafka gerenciado | perfil `kafka-sasl` | `security.protocol`, `sasl.mechanism` e `sasl.jaas.config` por variáveis de ambiente. |
| Reset da demonstração | `ResetDemo` + `db/demo/limpeza.sql` | Todo dia às 04:00 (São Paulo) volta as duas academias de demonstração ao estado inicial, numa única transação, sem tocar em nenhuma outra academia. |

## Passo a passo (VPS com Docker)

1. **Servidor:** qualquer VPS Linux com 2 vCPU e 4 GB de RAM, com Docker e Docker Compose v2.24 ou mais recente. A versão mínima é por causa do `!reset`.
2. **DNS:** crie um registro `A` (e `AAAA`, se houver IPv6) de `demo.seudominio.com.br` para o IP do servidor. Libere as portas 80 e 443 no firewall.
3. **Código:** `git clone` do repositório no servidor.
4. **Segredos:** crie o `.env` a partir do `.env.example` e preencha:

   ```bash
   DOMINIO=demo.seudominio.com.br
   POSTGRES_PASSWORD=$(openssl rand -base64 24)
   DB_APP_PASSWORD=$(openssl rand -base64 24)
   CHECKIN_CHAVE_QR=$(openssl rand -base64 32)
   GATEWAY_SEGREDO_WEBHOOK=$(openssl rand -base64 32)
   # JWT: gere a chave e cole o PEM numa linha, com \n no lugar das quebras de linha
   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt.pem
   ```

   Guarde o `.env` fora do controle de versão. Trocar `JWT_CHAVE_PRIVADA` derruba as sessões; trocar `CHECKIN_CHAVE_QR` invalida os QR Codes abertos (que valem 60 s de qualquer forma).
5. **Subir:**

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build --wait
   ```

   Na primeira subida o perfil `demo` carrega as academias de demonstração, e o Caddy obtém o certificado em alguns segundos.
6. **Conferir:**
   - `https://demo.seudominio.com.br` abre com cadeado;
   - os logins do README entram;
   - `docker compose logs backend | grep "demonstração"` mostra a carga.

## Kafka gerenciado (opcional)

O compose já traz um Kafka local, suficiente para a demonstração. Para usar um cluster gerenciado (Confluent Cloud, Aiven, Redpanda Cloud, Amazon MSK):

```bash
LOCGYM_PERFIS=prod,demo,kafka-sasl
KAFKA_BOOTSTRAP_SERVERS=pkc-xxxx.sa-east-1.aws.confluent.cloud:9092
KAFKA_SECURITY_PROTOCOL=SASL_SSL
KAFKA_SASL_MECHANISM=PLAIN
KAFKA_SASL_JAAS_CONFIG=org.apache.kafka.common.security.plain.PlainLoginModule required username="CHAVE" password="SEGREDO";
```

Crie no cluster os tópicos listados em [07 — Eventos](07-eventos.md) e dê permissão de leitura ao grupo `locgym-notificacao`. O backend também tenta criar os tópicos ao subir, se a conta tiver permissão. O serviço `kafka` local pode continuar parado.

## Reset da demonstração

- **Padrão:** `LOCGYM_DEMO_RESET_CRON=0 0 4 * * *`, todo dia às 04:00 de São Paulo. Use `-` para desligar.
- **O que volta ao estado inicial:** as academias *Tatame Norte* e *Equipe Litoral* (ids fixos). Os usuários criados por visitantes dentro delas são apagados, se não tiverem vínculo com outra academia.
- **O que não é tocado:** academias criadas pelo botão "Criar minha academia". Se a demo for pública, considere desligar o auto-cadastro ou limpar periodicamente as academias criadas por visitantes.
- **Atomicidade:** o reset roda numa transação; quem estiver usando a demo vê o estado anterior ou o novo, nunca uma mistura.

## WhatsApp e pagamentos de verdade (opcional)

- **WhatsApp Cloud API:**
  1. Crie um app na Meta, com um número de WhatsApp Business.
  2. Aprove um template chamado `locgym_aviso` (corpo com um parâmetro `{{1}}`, categoria *utility*).
  3. Preencha `WHATSAPP_TOKEN` e `WHATSAPP_PHONE_ID`.
  4. Em cada academia, ligue "Enviar avisos também por WhatsApp".

  Sem as credenciais, os avisos externos aparecem só no log, com o telefone mascarado.
- **Gateway de pagamento:** o PIX da demonstração é **simulado**. O BR Code é válido, mas nenhum banco recebe o dinheiro. Para um provedor real:
  1. implemente `GatewayPagamento` com o SDK ou a API dele;
  2. aponte o webhook do provedor para `POST /api/v1/webhooks/pagamentos/<provedor>`;
  3. adapte a verificação de assinatura ao formato do provedor.

  O registro do pagamento, a idempotência e a quitação continuam iguais.

## Operação

- **Backups:** `docker compose exec postgres pg_dump -U locgym locgym | gzip > backup-$(date +%F).sql.gz`, num cron diário. Copie o arquivo para fora do servidor.
- **Atualizar:** `git pull` e o mesmo `up -d --build --wait`. As migrations do Flyway rodam na subida. A PWA mostra "Nova versão disponível" para quem estiver com o app aberto.
- **Observabilidade:** `GET /actuator/health` é público (o nginx só repassa esse endpoint do Actuator). As métricas (`/actuator/prometheus`) ficam acessíveis apenas na rede interna do compose, por exemplo para um Prometheus no mesmo servidor.
- **Logs:** em JSON (ECS) no perfil `prod`, prontos para um coletor.
