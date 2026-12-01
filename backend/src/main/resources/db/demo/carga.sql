-- Carga de demonstração (perfil "demo"). Executada uma única vez pelo CargaDemo, numa transação, com o usuário da
-- aplicação: o RLS continua valendo, por isso cada bloco de academia define app.academia_id antes de inserir.
-- Todas as datas são relativas a "hoje" em America/Sao_Paulo, para a demo nunca envelhecer. Os ids são derivados
-- de chaves fixas (md5), então duas cargas em bancos diferentes geram os mesmos ids.
-- ${senha_hash} é substituído pelo CargaDemo pelo hash BCrypt da senha pública de demonstração.

create or replace function pg_temp.demo_uuid(chave text) returns uuid language sql immutable
as $f$ select md5('locgym-demo:' || chave)::uuid $f$;

-- CPF válido (dígitos verificadores) a partir de um número.
create or replace function pg_temp.demo_cpf(n int) returns char(11) language plpgsql immutable as $f$
declare
    base text := lpad((123456000 + n * 7919)::text, 9, '0');
    s int;
    d1 int;
    d2 int;
begin
    s := 0;
    for i in 1..9 loop s := s + substr(base, i, 1)::int * (11 - i); end loop;
    d1 := 11 - s % 11;
    if d1 >= 10 then d1 := 0; end if;
    s := 0;
    for i in 1..9 loop s := s + substr(base, i, 1)::int * (12 - i); end loop;
    s := s + d1 * 2;
    d2 := 11 - s % 11;
    if d2 >= 10 then d2 := 0; end if;
    return base || d1 || d2;
end
$f$;

create or replace function pg_temp.demo_usuario(p_email text, p_nome text, p_senha text) returns uuid language plpgsql as $f$
begin
    insert into usuario (id, email, nome, senha_hash, deve_trocar_senha)
    values (pg_temp.demo_uuid('usuario:' || p_email), p_email, p_nome, p_senha, false)
    -- no reset, um login de demonstração que sobreviveu (ex.: visitante criou outra academia com ele) volta à
    -- senha pública; o hash é novo a cada carga
    on conflict (email) do update set senha_hash = excluded.senha_hash, nome = excluded.nome, deve_trocar_senha = false;
    return (select id from usuario where email = p_email);
end
$f$;

create or replace function pg_temp.demo_aluno(p_acad uuid, p_n int, p_nome text, p_email text, p_status text, p_senha text)
    returns uuid language plpgsql as $f$
declare
    v_id uuid := pg_temp.demo_uuid('aluno:' || p_acad || ':' || p_n);
begin
    insert into aluno (id, academia_id, usuario_id, nome, cpf, telefone, data_nascimento, endereco, cidade, estado,
                       cep, status)
    values (v_id, p_acad, pg_temp.demo_usuario(p_email, p_nome, p_senha), p_nome, pg_temp.demo_cpf(p_n + 50 * (
            case when p_acad = '00000000-0000-4000-8000-000000000001' then 0 else 1 end)),
            '1198' || lpad((1000000 + p_n * 7331 % 8999999)::text, 7, '0'),
            date '1980-01-01' + (p_n * 397 % 9000), 'Rua das Palmeiras, ' || (10 + p_n * 3), 'São Paulo', 'SP',
            '0' || (4000000 + p_n * 1117), p_status);
    return v_id;
end
$f$;

-- Matrícula com todos os períodos de p_base até p_vigente_ate quitados (PAGO, ou abono no período p_abono) e,
-- opcionalmente, a cobrança em aberto do período seguinte (PENDENTE ou ATRASADO), como a rotina diária deixaria.
create or replace function pg_temp.demo_matricula(p_acad uuid, p_aluno uuid, p_plano uuid, p_valor numeric, p_meses int,
                                       p_base date, p_vigente_ate date, p_status text, p_aberta text,
                                       p_suspensa date, p_motivo text, p_hoje date, p_abono int)
    returns uuid language plpgsql as $f$
declare
    m uuid := pg_temp.demo_uuid('matricula:' || p_aluno);
    s date := p_base;
    n int := 0;
    c uuid;
    formas text[] := array['PIX', 'PIX', 'PIX', 'DINHEIRO', 'CARTAO_DEBITO', 'CARTAO_CREDITO', 'TRANSFERENCIA'];
begin
    insert into matricula (id, academia_id, aluno_id, plano_id, valor, periodicidade, data_inicio, data_base,
                           vigente_ate, status, suspensa_desde, motivo)
    values (m, p_acad, p_aluno, p_plano, p_valor,
            case p_meses when 1 then 'MENSAL' when 3 then 'TRIMESTRAL' when 6 then 'SEMESTRAL' else 'ANUAL' end,
            p_base, p_base, p_vigente_ate, p_status, p_suspensa, p_motivo);
    while s < p_vigente_ate loop
        c := pg_temp.demo_uuid('cobranca:' || m || ':' || n);
        if n = p_abono then
            insert into pagamento (id, academia_id, matricula_id, aluno_id, valor, vencimento, periodo_inicio,
                                   periodo_fim, status, motivo_cancelamento)
            values (c, p_acad, m, p_aluno, p_valor, s, s, (p_base + make_interval(months => p_meses * (n + 1)))::date,
                    'CANCELADO', 'Abono: afastamento por lesão no joelho');
        else
            insert into pagamento (id, academia_id, matricula_id, aluno_id, valor, vencimento, periodo_inicio,
                                   periodo_fim, status, data_pagamento, forma)
            values (c, p_acad, m, p_aluno, p_valor, s, s, (p_base + make_interval(months => p_meses * (n + 1)))::date,
                    'PAGO', least(s - abs(hashtext(c::text)) % 4, p_hoje),
                    formas[1 + abs(hashtext(c::text || 'forma')) % 7]);
        end if;
        insert into matricula_periodo (id, academia_id, matricula_id, inicio, fim, cobranca_id)
        values (pg_temp.demo_uuid('periodo:' || c), p_acad, m, s,
                (p_base + make_interval(months => p_meses * (n + 1)))::date, c);
        n := n + 1;
        s := (p_base + make_interval(months => p_meses * n))::date;
    end loop;
    if p_aberta is not null then
        insert into pagamento (id, academia_id, matricula_id, aluno_id, valor, vencimento, periodo_inicio,
                               periodo_fim, status)
        values (pg_temp.demo_uuid('cobranca:' || m || ':' || n), p_acad, m, p_aluno, p_valor, s, s,
                (p_base + make_interval(months => p_meses * (n + 1)))::date, p_aberta);
    end if;
    return m;
end
$f$;

-- Matrícula ATIVA em dia: começou há p_meses_atras meses no dia p_dia; vigente até o primeiro fim de período depois
-- de hoje; se o vencimento está a até 7 dias, a cobrança seguinte já existe (PENDENTE), como a rotina geraria.
create or replace function pg_temp.demo_em_dia(p_acad uuid, p_aluno uuid, p_plano uuid, p_valor numeric, p_meses int,
                                    p_meses_atras int, p_dia int, p_hoje date, p_abono int) returns uuid
    language plpgsql as $f$
declare
    ref date := (p_hoje - make_interval(months => p_meses_atras))::date;
    base date := make_date(extract(year from ref)::int, extract(month from ref)::int, p_dia);
    n int := 1;
    vigente date;
begin
    while (base + make_interval(months => p_meses * n))::date <= p_hoje loop
        n := n + 1;
    end loop;
    vigente := (base + make_interval(months => p_meses * n))::date;
    return pg_temp.demo_matricula(p_acad, p_aluno, p_plano, p_valor, p_meses, base, vigente, 'ATIVA',
            case when vigente - 7 <= p_hoje then 'PENDENTE' end, null, null, p_hoje, p_abono);
end
$f$;

-- Matrícula com a cobrança que venceu por volta de p_vencimento em atraso: ATIVA na carência (10 dias), senão
-- VENCIDA. O vencimento real é recalculado a partir da data-base (dias 29–31 não existem em todo mês).
create or replace function pg_temp.demo_atrasada(p_acad uuid, p_aluno uuid, p_plano uuid, p_valor numeric,
                                      p_vencimento date, p_meses_pagos int, p_hoje date) returns uuid
    language plpgsql as $f$
declare
    base date := (p_vencimento - make_interval(months => p_meses_pagos))::date;
    vencimento date := (base + make_interval(months => p_meses_pagos))::date;
begin
    return pg_temp.demo_matricula(p_acad, p_aluno, p_plano, p_valor, 1, base, vencimento,
            case when vencimento + 10 >= p_hoje then 'ATIVA' else 'VENCIDA' end, 'ATRASADO', null, null, p_hoje, -1);
end
$f$;

-- Check-ins dos últimos 60 dias: cada aluno ATIVO com matrícula vigente na data vai a algumas aulas da grade
-- (escolha determinística por hash), chegando de 20 min antes a 15 min depois do início; aos domingos, alguns
-- treinam livre. Nada depois de "agora". Pontualidade com a tolerância de 10 min da academia. Os "sumidos" pararam
-- de treinar há 25 dias (aparecem no relatório de risco de evasão).
create or replace function pg_temp.demo_presencas(p_acad uuid, p_hoje date, p_agora timestamp, p_admin uuid, p_assiduo uuid,
                                                  p_sumidos uuid[])
    returns void language plpgsql as $f$
begin
    create temp table demo_presenca (horario_id uuid, data date, aluno_id uuid, hora time(0)) on commit drop;

    insert into demo_presenca
    select x.horario_id, x.dia, x.aluno_id, x.hora
      from (select h.id as horario_id, d.dia, a.id as aluno_id,
                   (h.inicio + make_interval(mins => abs(hashtext(a.id::text || d.dia || h.id || 'h')) % 36 - 20))::time(0) as hora,
                   abs(hashtext(a.id::text || d.dia || h.id)) % 100 as sorteio,
                   case when a.id = p_assiduo then 60 else 14 + abs(hashtext(a.id::text)) % 22 end as frequencia
              from (select cast(g as date) as dia from generate_series(p_hoje - 59, p_hoje, interval '1 day') g) d
              join horario h on h.status = 'ATIVO' and h.dia_semana = extract(isodow from d.dia)
              join aluno a on a.status = 'ATIVO'
              join matricula m on m.aluno_id = a.id and m.status <> 'CANCELADA'
             where d.dia >= m.data_inicio
               and d.dia <= case m.status when 'ATIVA' then p_hoje
                                          when 'VENCIDA' then m.vigente_ate + 10
                                          when 'SUSPENSA' then m.suspensa_desde - 1
                                          else p_hoje - 1000 end) x
     where x.sorteio < x.frequencia and x.dia + x.hora <= p_agora
       and not (x.aluno_id = any(p_sumidos) and x.dia > p_hoje - 25);

    insert into demo_presenca
    select null, d.dia, a.id, (time '09:30' + make_interval(mins => abs(hashtext(a.id::text || d.dia)) % 90))::time(0)
      from (select cast(g as date) as dia from generate_series(p_hoje - 59, p_hoje, interval '1 day') g) d
      join aluno a on a.status = 'ATIVO'
      join matricula m on m.aluno_id = a.id and m.status = 'ATIVA'
     where extract(isodow from d.dia) = 7 and d.dia >= m.data_inicio
       and abs(hashtext(a.id::text || d.dia || 'livre')) % 100 < 20
       and not (a.id = any(p_sumidos) and d.dia > p_hoje - 25)
       and d.dia + time '11:00' <= p_agora;

    insert into aula (id, academia_id, horario_id, data, inicio, fim, professor_id, tipo)
    select pg_temp.demo_uuid('aula:' || h.id || ':' || p.data), p_acad, h.id, p.data, h.inicio, h.fim,
           h.professor_id, h.tipo
      from (select distinct horario_id, data from demo_presenca where horario_id is not null) p
      join horario h on h.id = p.horario_id;

    insert into checkin (id, academia_id, aluno_id, aula_id, data, hora, registrado_em, origem, pontualidade,
                         status, registrado_por)
    select pg_temp.demo_uuid('checkin:' || p.aluno_id || ':' || p.data || ':' || coalesce(p.horario_id::text, 'livre')),
           p_acad, p.aluno_id,
           case when p.horario_id is not null then pg_temp.demo_uuid('aula:' || p.horario_id || ':' || p.data) end,
           p.data, p.hora, (p.data + p.hora) at time zone 'America/Sao_Paulo',
           case when manual then 'MANUAL' else 'QR' end,
           case when p.horario_id is null then null
                when p.hora <= h.inicio + interval '10 minutes' then 'PONTUAL' else 'ATRASADO' end,
           'ATIVO', case when manual then p_admin end
      from (select *, abs(hashtext(aluno_id::text || data || 'origem')) % 12 = 0 as manual from demo_presenca) p
      left join horario h on h.id = p.horario_id;

    drop table demo_presenca;
end
$f$;

do $demo$
declare
    hoje date := (now() at time zone 'America/Sao_Paulo')::date;
    agora timestamp := now() at time zone 'America/Sao_Paulo';
    senha text := '${senha_hash}';
    tatame uuid := '00000000-0000-4000-8000-000000000001';
    litoral uuid := '00000000-0000-4000-8000-000000000002';
    admin_tatame uuid;
    multi uuid;
    mensal uuid;
    trimestral uuid;
    anual uuid;
    rafael uuid;
    juliana uuid;
    marcos uuid;
    sergio uuid;
    aluno uuid;
    ana uuid;
    alvo record;
    nomes text[] := array[
        'Ana Beatriz Souza', 'Diego Martins', 'Camila Ferreira', 'Lucas Oliveira', 'Mariana Costa',
        'Rafael Nogueira', 'Fernanda Ribeiro', 'Thiago Almeida', 'Juliana Barros', 'Gabriel Santos',
        'Larissa Mendes', 'Pedro Henrique Lima', 'Beatriz Carvalho', 'Matheus Rocha', 'Isabela Pires',
        'Gustavo Teixeira', 'Letícia Moraes', 'Felipe Araújo', 'Natália Gomes', 'Bruno Cardoso',
        'Vanessa Duarte', 'Rodrigo Pacheco', 'Carolina Freitas', 'Eduardo Vieira', 'Aline Monteiro',
        'Vinícius Batista', 'Patrícia Lopes', 'André Sampaio', 'Renato Queiroz', 'Sofia Campos'];
    email text;
    status_aluno text;
    plano uuid;
    valor numeric;
    meses int;
begin
    -- ===== Academia Tatame Norte =====
    insert into academia (id, nome, cnpj, endereco, cidade, estado, cep, telefone, email, status)
    values (tatame, 'Tatame Norte Jiu-Jitsu', '11444777000161', 'Av. Engenheiro Caetano Álvares, 1500',
            'São Paulo', 'SP', '02546000', '1132654000', 'contato@tatame.example', 'ATIVA');
    perform set_config('app.academia_id', tatame::text, true);

    admin_tatame := pg_temp.demo_usuario('admin@tatame.example', 'Renata Figueiredo', senha);
    insert into administrador_academia (usuario_id, academia_id, nome)
    values (admin_tatame, tatame, 'Renata Figueiredo');

    rafael := pg_temp.demo_uuid('professor:rafael');
    juliana := pg_temp.demo_uuid('professor:juliana');
    marcos := pg_temp.demo_uuid('professor:marcos');
    sergio := pg_temp.demo_uuid('professor:sergio');
    insert into professor (id, academia_id, nome, email, telefone, especialidade, status) values
        (rafael, tatame, 'Rafael Couto', 'rafael@tatame.example', '11987650001', 'Faixa preta 3º grau — Gi', 'ATIVO'),
        (juliana, tatame, 'Juliana Prado', 'juliana@tatame.example', '11987650002', 'Faixa preta — No-Gi', 'ATIVO'),
        (marcos, tatame, 'Marcos Tavares', 'marcos@tatame.example', '11987650003', 'Faixa marrom — Kids', 'ATIVO'),
        (sergio, tatame, 'Sérgio Lemos', 'sergio@tatame.example', '11987650004', 'Faixa preta — Defesa pessoal',
         'INATIVO');

    mensal := pg_temp.demo_uuid('plano:tatame:mensal');
    trimestral := pg_temp.demo_uuid('plano:tatame:trimestral');
    anual := pg_temp.demo_uuid('plano:tatame:anual');
    insert into plano (id, academia_id, nome, descricao, valor, periodicidade, status) values
        (mensal, tatame, 'Mensal', 'Acesso livre à grade, renovação mensal', 180.00, 'MENSAL', 'ATIVO'),
        (trimestral, tatame, 'Trimestral', 'Três meses com desconto', 495.00, 'TRIMESTRAL', 'ATIVO'),
        (anual, tatame, 'Anual', 'Doze meses com o melhor preço', 1800.00, 'ANUAL', 'ATIVO');

    insert into horario (id, academia_id, professor_id, dia_semana, inicio, fim, tipo, status)
    select pg_temp.demo_uuid('horario:tatame:' || g.dia || ':' || g.inicio), tatame, g.professor, g.dia,
           g.inicio::time, g.fim::time, g.tipo, 'ATIVO'
      from (values (1, '07:00', '08:00', 'Gi — manhã', rafael), (3, '07:00', '08:00', 'Gi — manhã', rafael),
                   (5, '07:00', '08:00', 'Gi — manhã', rafael), (3, '12:00', '13:00', 'Gi — almoço', marcos),
                   (1, '19:00', '20:30', 'Gi', rafael), (3, '19:00', '20:30', 'Gi', rafael),
                   (2, '18:00', '19:00', 'Kids', marcos), (4, '18:00', '19:00', 'Kids', marcos),
                   (2, '19:30', '20:30', 'No-Gi', juliana), (4, '19:30', '20:30', 'No-Gi', juliana),
                   (5, '19:00', '20:00', 'Treino de competição', marcos),
                   (6, '10:00', '11:30', 'Open mat', juliana)) as g(dia, inicio, fim, tipo, professor);

    for i in 1..30 loop
        email := case i when 1 then 'aluno@tatame.example' when 2 then 'atrasado@tatame.example'
                        else 'aluno' || lpad(i::text, 2, '0') || '@tatame.example' end;
        status_aluno := case when i in (27, 28) then 'INATIVO' when i = 29 then 'CANCELADO' else 'ATIVO' end;
        aluno := pg_temp.demo_aluno(tatame, i, nomes[i], email, status_aluno, senha);
        if i = 1 then ana := aluno; end if;
        plano := case when i in (10, 20) then anual when i in (5, 15) then trimestral else mensal end;
        valor := case when i in (10, 20) then 1800.00 when i in (5, 15) then 495.00 else 180.00 end;
        meses := case when i in (10, 20) then 12 when i in (5, 15) then 3 else 1 end;
        case
            when i = 2 then perform pg_temp.demo_atrasada(tatame, aluno, mensal, 180.00, hoje - 4, 5, hoje);
            when i = 21 then perform pg_temp.demo_atrasada(tatame, aluno, mensal, 180.00, hoje - 2, 3, hoje);
            when i = 22 then perform pg_temp.demo_atrasada(tatame, aluno, mensal, 180.00, hoje - 8, 7, hoje);
            when i = 23 then perform pg_temp.demo_atrasada(tatame, aluno, mensal, 180.00, hoje - 20, 4, hoje);
            when i = 24 then perform pg_temp.demo_atrasada(tatame, aluno, mensal, 180.00, hoje - 35, 2, hoje);
            when i = 25 then
                perform pg_temp.demo_matricula(tatame, aluno, mensal, 180.00, 1,
                        (date_trunc('month', hoje - interval '2 months') + interval '14 days')::date,
                        (date_trunc('month', hoje + interval '1 month') + interval '14 days')::date,
                        'SUSPENSA', null, hoje - 6, 'Viagem a trabalho', hoje, -1);
            when i = 26 then
                perform pg_temp.demo_matricula(tatame, aluno, mensal, 180.00, 1, hoje + 2, hoje + 2, 'PENDENTE',
                        'PENDENTE', null, null, hoje, -1);
            when i in (27, 28, 29) then
                perform pg_temp.demo_matricula(tatame, aluno, mensal, 180.00, 1,
                        (date_trunc('month', hoje - interval '10 months') + interval '4 days')::date,
                        (date_trunc('month', hoje - interval '6 months') + interval '4 days')::date,
                        'CANCELADA', null, null, 'Mudou de cidade', hoje, -1);
            when i = 30 then
                perform pg_temp.demo_em_dia(tatame, aluno, mensal, 180.00, 1, 4, 12, hoje, 1);
            else
                perform pg_temp.demo_em_dia(tatame, aluno, plano, valor, meses,
                        case meses when 1 then 1 + (i * 5) % 9 when 3 then 1 + i % 5 else 1 + i % 10 end,
                        1 + (i * 11) % 28, hoje, -1);
        end case;
    end loop;

    -- Usuário com dois vínculos: aluno aqui e administrador da Equipe Litoral.
    multi := pg_temp.demo_usuario('multi@demo.example', 'Paulo Henrique Alves', senha);
    aluno := pg_temp.demo_uuid('aluno:' || tatame || ':31');
    insert into aluno (id, academia_id, usuario_id, nome, cpf, telefone, data_nascimento, endereco, cidade, estado,
                       cep, status)
    values (aluno, tatame, multi, 'Paulo Henrique Alves', pg_temp.demo_cpf(31), '11977776666', date '1988-03-14',
            'Rua Voluntários da Pátria, 2200', 'São Paulo', 'SP', '02011000', 'ATIVO');
    perform pg_temp.demo_em_dia(tatame, aluno, mensal, 180.00, 1, 3, 20, hoje, -1);

    perform pg_temp.demo_presencas(tatame, hoje, agora, admin_tatame, ana,
            array[pg_temp.demo_uuid('aluno:' || tatame || ':12'), pg_temp.demo_uuid('aluno:' || tatame || ':17')]);

    -- Um registro excluído e um corrigido, como a recepção faria.
    update checkin set status = 'EXCLUIDO', motivo = 'Lançado em duplicidade pela recepção'
     where id = (select id from checkin
                  where aluno_id = pg_temp.demo_uuid('aluno:' || tatame || ':3') and data < hoje - 3
                  order by data desc, hora desc limit 1);
    select c.id, c.aluno_id, c.aula_id, c.data, c.hora into alvo
      from checkin c
     where c.aluno_id = pg_temp.demo_uuid('aluno:' || tatame || ':4') and c.aula_id is not null and c.status = 'ATIVO'
       and c.data < hoje   -- hora + 40 min nunca cai no futuro
     order by c.data desc, c.hora desc limit 1;
    if found then
        insert into checkin (id, academia_id, aluno_id, aula_id, data, hora, registrado_em, origem, pontualidade,
                             status, motivo, substituido_por, registrado_por)
        values (pg_temp.demo_uuid('checkin:corrigido'), tatame, alvo.aluno_id, alvo.aula_id, alvo.data,
                (alvo.hora + interval '40 minutes')::time(0),
                (alvo.data + alvo.hora) at time zone 'America/Sao_Paulo', 'MANUAL', 'ATRASADO', 'CORRIGIDO',
                'Horário lançado errado', alvo.id, admin_tatame);
    end if;

    -- Avisos de exemplo (a carga não passa pelo Kafka, então os avisos que o consumidor criaria vêm prontos):
    -- atrasos no portal e por WhatsApp (um envio falhou, para o "Reenviar") e pagamentos dos últimos 7 dias.
    update academia set notificacoes_whatsapp = true where id = tatame;
    insert into notificacao (id, academia_id, aluno_id, evento_id, tipo, canal, destino, mensagem, status, tentativas,
                             ultimo_erro, lida_em, criada_em, enviada_em)
    select pg_temp.demo_uuid('notificacao:' || c.id || ':' || canal), tatame, c.aluno_id,
           pg_temp.demo_uuid('evento:atraso:' || c.id), 'COBRANCA_ATRASADA', canal,
           case when canal = 'WHATSAPP' then '+55' || regexp_replace(a.telefone, '\D', '', 'g') end,
           'Olá, ' || split_part(a.nome, ' ', 1) || '! Sua mensalidade de R$ '
               || replace(to_char(c.valor, 'FM999990.00'), '.', ',') || ' venceu em ' || to_char(c.vencimento, 'DD/MM')
               || '. Regularize na recepção para continuar treinando.',
           case when canal = 'WHATSAPP' and a.id = pg_temp.demo_uuid('aluno:' || tatame || ':22') then 'FALHOU'
                else 'ENVIADA' end,
           case when canal = 'WHATSAPP' and a.id = pg_temp.demo_uuid('aluno:' || tatame || ':22') then 1 else 0 end,
           case when canal = 'WHATSAPP' and a.id = pg_temp.demo_uuid('aluno:' || tatame || ':22')
                then 'WhatsApp 400: (#131026) Message undeliverable' end,
           null,
           (c.vencimento + 1 + time '00:10') at time zone 'America/Sao_Paulo',
           case when not (canal = 'WHATSAPP' and a.id = pg_temp.demo_uuid('aluno:' || tatame || ':22'))
                then (c.vencimento + 1 + time '00:11') at time zone 'America/Sao_Paulo' end
      from pagamento c
      join aluno a on a.id = c.aluno_id
      cross join (values ('IN_APP'), ('WHATSAPP')) as canais(canal)
     where c.status = 'ATRASADO' and c.vencimento < hoje;

    insert into notificacao (id, academia_id, aluno_id, evento_id, tipo, canal, mensagem, status, lida_em, criada_em,
                             enviada_em)
    select pg_temp.demo_uuid('notificacao:pago:' || c.id), tatame, c.aluno_id, pg_temp.demo_uuid('evento:pago:' || c.id),
           'PAGAMENTO_CONFIRMADO', 'IN_APP',
           'Olá, ' || split_part(a.nome, ' ', 1) || '! Recebemos seu pagamento de R$ '
               || replace(to_char(c.valor, 'FM999990.00'), '.', ',') || '. Obrigado!',
           'ENVIADA',
           case when c.data_pagamento < hoje - 3 then (c.data_pagamento + time '20:00') at time zone 'America/Sao_Paulo' end,
           (c.data_pagamento + time '10:00') at time zone 'America/Sao_Paulo',
           (c.data_pagamento + time '10:00') at time zone 'America/Sao_Paulo'
      from pagamento c
      join aluno a on a.id = c.aluno_id
     where c.status = 'PAGO' and c.data_pagamento between hoje - 7 and hoje - 1;

    -- ===== Equipe Litoral (pequena; mostra o isolamento entre academias) =====
    insert into academia (id, nome, cnpj, endereco, cidade, estado, cep, telefone, email, status)
    values (litoral, 'Equipe Litoral BJJ', '45289013000160', 'Av. Presidente Wilson, 300', 'Santos', 'SP',
            '11065200', '1332210000', 'contato@litoral.example', 'ATIVA');
    perform set_config('app.academia_id', litoral::text, true);
    insert into administrador_academia (usuario_id, academia_id, nome) values (multi, litoral, 'Paulo Henrique Alves');

    insert into professor (id, academia_id, nome, email, telefone, especialidade, status)
    values (pg_temp.demo_uuid('professor:litoral'), litoral, 'Bruno Antunes', 'bruno@litoral.example',
            '13987650001', 'Faixa preta 2º grau', 'ATIVO');
    plano := pg_temp.demo_uuid('plano:litoral:mensal');
    insert into plano (id, academia_id, nome, descricao, valor, periodicidade, status)
    values (plano, litoral, 'Mensal', 'Treinos livres', 150.00, 'MENSAL', 'ATIVO');
    insert into horario (id, academia_id, professor_id, dia_semana, inicio, fim, tipo, status)
    select pg_temp.demo_uuid('horario:litoral:' || g.dia), litoral, pg_temp.demo_uuid('professor:litoral'), g.dia,
           g.inicio::time, g.fim::time, 'Gi', 'ATIVO'
      from (values (1, '20:00', '21:00'), (3, '20:00', '21:00'), (6, '09:00', '10:30')) as g(dia, inicio, fim);
    for i in 1..6 loop
        aluno := pg_temp.demo_aluno(litoral, i,
                (array['Caio Rezende', 'Bianca Amaral', 'Otávio Fontes', 'Lívia Marques', 'Henrique Prates',
                       'Daniela Siqueira'])[i],
                'aluno' || lpad(i::text, 2, '0') || '@litoral.example', 'ATIVO', senha);
        if i = 6 then
            perform pg_temp.demo_atrasada(litoral, aluno, plano, 150.00, hoje - 3, 2, hoje);
        else
            perform pg_temp.demo_em_dia(litoral, aluno, plano, 150.00, 1, 1 + i % 4, 2 + i * 4, hoje, -1);
        end if;
    end loop;
    perform pg_temp.demo_presencas(litoral, hoje, agora, multi, null, array[]::uuid[]);
end
$demo$;
