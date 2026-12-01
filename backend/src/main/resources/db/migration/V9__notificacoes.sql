-- Fase 6: avisos aos alunos, nascidos dos eventos do Kafka (no máximo um por evento e canal). Tabela de tenant com RLS.

create table notificacao (
    id                uuid primary key,
    academia_id       uuid         not null references academia (id),
    aluno_id          uuid         not null references aluno (id),
    evento_id         uuid         not null,
    tipo              varchar(30)  not null,
    canal             varchar(10)  not null check (canal in ('IN_APP', 'WHATSAPP')),
    destino           varchar(20),                     -- telefone E.164 (WhatsApp)
    mensagem          varchar(500) not null,
    status            varchar(10)  not null check (status in ('PENDENTE', 'ENVIADA', 'FALHOU', 'DESCARTADA')),
    tentativas        int          not null default 0,
    proxima_tentativa timestamptz,
    ultimo_erro       varchar(300),
    lida_em           timestamptz,
    criada_em         timestamptz  not null default now(),
    enviada_em        timestamptz,
    -- reentrega do mesmo evento pelo Kafka (at-least-once) não duplica o aviso
    constraint ux_notificacao_evento_canal unique (evento_id, canal),
    check ((status = 'PENDENTE') = (proxima_tentativa is not null))
);
create index ix_notificacao_pendentes on notificacao (academia_id, proxima_tentativa) where status = 'PENDENTE';
create index ix_notificacao_aluno on notificacao (academia_id, aluno_id, criada_em desc);
create index ix_notificacao_academia on notificacao (academia_id, criada_em desc);

alter table notificacao enable row level security;
alter table notificacao force row level security;
create policy tenant_isolamento on notificacao
    using (academia_id = nullif(current_setting('app.academia_id', true), '')::uuid)
    with check (academia_id = nullif(current_setting('app.academia_id', true), '')::uuid);

-- Envio por WhatsApp é opt-in de cada academia.
alter table academia add column notificacoes_whatsapp boolean not null default false;
