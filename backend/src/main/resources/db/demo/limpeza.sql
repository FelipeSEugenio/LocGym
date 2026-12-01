-- Reset da demonstração: apaga SÓ as duas academias de demonstração (ids fixos) e os usuários criados nelas que
-- não têm vínculo com nenhuma outra academia. Roda na mesma transação que recarrega o carga.sql (ResetDemo).

do $limpeza$
declare
    demos uuid[] := array['00000000-0000-4000-8000-000000000001',
                          '00000000-0000-4000-8000-000000000002']::uuid[];
    acad uuid;
    u uuid;
begin
    create temp table if not exists demo_usuarios_reset (id uuid primary key) on commit drop;

    foreach acad in array demos loop
        perform set_config('app.academia_id', acad::text, true);   -- RLS: cada academia no seu contexto
        insert into demo_usuarios_reset select usuario_id from aluno where academia_id = acad on conflict do nothing;
        insert into demo_usuarios_reset select usuario_id from administrador_academia where academia_id = acad
            on conflict do nothing;
        delete from notificacao where academia_id = acad;
        delete from pagamento_online where academia_id = acad;
        delete from checkin where academia_id = acad;
        delete from aula where academia_id = acad;
        delete from horario where academia_id = acad;
        delete from matricula_periodo where academia_id = acad;
        delete from pagamento where academia_id = acad;
        delete from matricula where academia_id = acad;
        delete from auditoria where academia_id = acad;
        delete from aluno where academia_id = acad;
        delete from professor where academia_id = acad;
        delete from plano where academia_id = acad;
        delete from administrador_academia where academia_id = acad;
        delete from academia where id = acad;
    end loop;
    perform set_config('app.academia_id', '', true);

    -- Usuário sem vínculo restante (vinculos_do_usuario enxerga todas as academias) sai junto. Se ainda houver
    -- referência em outra academia (ex.: aluno CANCELADO), o usuário fica.
    -- sessões de todos os usuários das academias de demonstração caem, inclusive dos que forem mantidos
    update refresh_token set revogado_em = now()
     where usuario_id in (select id from demo_usuarios_reset) and revogado_em is null;

    for u in select id from demo_usuarios_reset loop
        if not exists (select 1 from vinculos_do_usuario(u)) then
            begin
                delete from refresh_token where usuario_id = u;
                delete from usuario where id = u;
            exception when foreign_key_violation then
                null;
            end;
        end if;
    end loop;
    drop table demo_usuarios_reset;
end
$limpeza$;
