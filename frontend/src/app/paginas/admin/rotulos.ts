export const ROTULO_STATUS: Record<string, string> = {
  ATIVO: 'Ativo',
  INATIVO: 'Inativo',
  CANCELADO: 'Cancelado',
  ATIVA: 'Ativa',
  INATIVA: 'Inativa',
};

export const ROTULO_PERIODICIDADE: Record<string, string> = {
  MENSAL: 'Mensal',
  TRIMESTRAL: 'Trimestral',
  SEMESTRAL: 'Semestral',
  ANUAL: 'Anual',
};

export function formatarCpf(cpf: string): string {
  return cpf.length === 11 ? `${cpf.slice(0, 3)}.${cpf.slice(3, 6)}.${cpf.slice(6, 9)}-${cpf.slice(9)}` : cpf;
}

const MOEDA = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

export function formatarMoeda(valor: number): string {
  return MOEDA.format(valor);
}

export const ROTULO_MATRICULA: Record<string, string> = {
  PENDENTE: 'Pendente',
  ATIVA: 'Ativa',
  VENCIDA: 'Vencida',
  SUSPENSA: 'Suspensa',
  CANCELADA: 'Cancelada',
};

export const ROTULO_COBRANCA: Record<string, string> = {
  PENDENTE: 'Pendente',
  PAGO: 'Paga',
  ATRASADO: 'Atrasada',
  CANCELADO: 'Abonada/cancelada',
};

export const ROTULO_FORMA: Record<string, string> = {
  DINHEIRO: 'Dinheiro',
  PIX: 'PIX',
  CARTAO_CREDITO: 'Cartão de crédito',
  CARTAO_DEBITO: 'Cartão de débito',
  TRANSFERENCIA: 'Transferência',
};

/** Classe CSS do chip de status (cores em listas.scss). */
export const COR_STATUS: Record<string, string> = {
  ATIVA: 'ok', PAGO: 'ok',
  PENDENTE: 'atencao',
  VENCIDA: 'alerta', ATRASADO: 'alerta',
  SUSPENSA: 'neutro', CANCELADA: 'neutro', CANCELADO: 'neutro',
};

/** AAAA-MM-DD → dd/MM/aaaa (sem passar por Date, para não sofrer com fuso). */
export function formatarData(iso: string | null | undefined): string {
  if (!iso) return '—';
  const [a, m, d] = iso.split('-');
  return `${d}/${m}/${a}`;
}

/** Dia da semana ISO: 1 = segunda … 7 = domingo. */
export const ROTULO_DIA_SEMANA: Record<number, string> = {
  1: 'Segunda',
  2: 'Terça',
  3: 'Quarta',
  4: 'Quinta',
  5: 'Sexta',
  6: 'Sábado',
  7: 'Domingo',
};

export const ROTULO_ORIGEM: Record<string, string> = { QR: 'QR Code', MANUAL: 'Manual' };

export const ROTULO_PONTUALIDADE: Record<string, string> = { PONTUAL: 'Pontual', ATRASADO: 'Atrasado' };

export const ROTULO_STATUS_CHECKIN: Record<string, string> = {
  ATIVO: 'Válido',
  CORRIGIDO: 'Corrigido',
  EXCLUIDO: 'Excluído',
};

export const ROTULO_STATUS_NOTIFICACAO: Record<string, string> = {
  PENDENTE: 'Pendente',
  ENVIADA: 'Enviada',
  FALHOU: 'Falhou',
  DESCARTADA: 'Descartada',
};

export const COR_NOTIFICACAO: Record<string, string> = { PENDENTE: 'atencao', ENVIADA: 'ok', FALHOU: 'alerta', DESCARTADA: 'neutro' };

export const ROTULO_CANAL: Record<string, string> = { IN_APP: 'No portal', WHATSAPP: 'WhatsApp' };

export const ROTULO_TIPO_NOTIFICACAO: Record<string, string> = {
  COBRANCA_GERADA: 'Cobrança gerada',
  COBRANCA_ATRASADA: 'Cobrança atrasada',
  PAGAMENTO_CONFIRMADO: 'Pagamento confirmado',
  MATRICULA_VENCIDA: 'Matrícula vencida',
  MATRICULA_RENOVADA: 'Matrícula renovada',
  CHECKIN_CONFIRMADO: 'Check-in',
};

const DATA_HORA_SP = new Intl.DateTimeFormat('pt-BR', { timeZone: 'America/Sao_Paulo', day: '2-digit', month: '2-digit',
  year: 'numeric', hour: '2-digit', minute: '2-digit' });

/** Instante ISO → "dd/MM/aaaa, HH:mm" em São Paulo. */
export function formatarDataHora(iso: string | null | undefined): string {
  return iso ? DATA_HORA_SP.format(new Date(iso)) : '—';
}
