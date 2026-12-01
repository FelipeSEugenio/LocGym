-- Fase 6: cobranças PIX geradas pelo gateway (simulado) e confirmadas por webhook. Tabela de tenant com RLS.

create table pagamento_online (
    id           uuid primary key,
    academia_id  uuid           not null references academia (id),
    cobranca_id  uuid           not null references pagamento (id),
    aluno_id     uuid           not null references aluno (id),
    provedor     varchar(20)    not null,
    id_externo   varchar(64)    not null,
    copia_e_cola varchar(512)   not null,
    valor        numeric(10, 2) not null check (valor > 0),
    status       varchar(10)    not null check (status in ('CRIADO', 'PAGO', 'EXPIRADO')),
    expira_em    timestamptz    not null,
    criado_em    timestamptz    not null default now(),
    pago_em      timestamptz,
    -- o webhook chega pelo id do provedor: um registro por id, e confirmação repetida não duplica nada
    constraint ux_pagamento_online_id_externo unique (id_externo),
    check ((status = 'PAGO') = (pago_em is not null))
);
create index ix_pagamento_online_cobranca on pagamento_online (academia_id, cobranca_id);

alter table pagamento_online enable row level security;
alter table pagamento_online force row level security;
create policy tenant_isolamento on pagamento_online
    using (academia_id = nullif(current_setting('app.academia_id', true), '')::uuid)
    with check (academia_id = nullif(current_setting('app.academia_id', true), '')::uuid);

-- O webhook chega sem usuário nem academia: esta função (security definer, como vinculos_do_usuario) devolve só a
-- academia dona do id externo; o resto do processamento roda no contexto dessa academia, sob RLS.
create function academia_do_pagamento_online(p_id_externo text)
    returns uuid
    language sql
    stable
    security definer
    set search_path = public
as $$
    select academia_id from pagamento_online where id_externo = p_id_externo
$$;
revoke all on function academia_do_pagamento_online(text) from public;
grant execute on function academia_do_pagamento_online(text) to ${app_usuario};
