import { TestBed } from '@angular/core/testing';
import { GraficoBarras, ItemGrafico } from './grafico-barras';

function montar(dados: ItemGrafico[], orientacao: 'vertical' | 'horizontal' = 'vertical',
                formato?: (v: number) => string) {
  TestBed.configureTestingModule({ imports: [GraficoBarras] });
  const fixture = TestBed.createComponent(GraficoBarras);
  fixture.componentRef.setInput('dados', dados);
  fixture.componentRef.setInput('titulo', 'Frequência');
  fixture.componentRef.setInput('orientacao', orientacao);
  if (formato) fixture.componentRef.setInput('formato', formato);
  fixture.detectChanges();
  return fixture.nativeElement as HTMLElement;
}

describe('GraficoBarras', () => {
  it('alturasProporcionaisAoMaior', () => {
    const el = montar([{ rotulo: 'seg', valor: 10 }, { rotulo: 'ter', valor: 5 }, { rotulo: 'qua', valor: 0 }]);
    const alturas = Array.from(el.querySelectorAll('rect.barra')).map((r) => Number(r.getAttribute('height')));
    expect(alturas).toHaveLength(3);
    expect(alturas[1]).toBeCloseTo(alturas[0] / 2);
    expect(alturas[2]).toBe(0);
  });

  it('todosZerosNaoQuebra', () => {
    const el = montar([{ rotulo: 'a', valor: 0 }, { rotulo: 'b', valor: 0 }]);
    const atributos = Array.from(el.querySelectorAll('rect.barra'))
      .flatMap((r) => ['x', 'y', 'width', 'height'].map((a) => r.getAttribute(a)));
    expect(atributos.every((v) => v !== null && !v.includes('NaN'))).toBe(true);
  });

  it('listaVaziaMostraMensagem', () => {
    const el = montar([]);
    expect(el.textContent).toContain('Sem dados no período');
    expect(el.querySelector('svg')).toBeNull();
  });

  it('cadaBarraTemAriaLabelComValorFormatado', () => {
    const el = montar([{ rotulo: '05/11', valor: 150 }], 'vertical', (v) => `R$ ${v}`);
    expect(el.querySelector('rect.barra')?.getAttribute('aria-label')).toBe('05/11: R$ 150');
  });

  it('tabelaAcessivelComOsDados', () => {
    const el = montar([{ rotulo: 'Gi', valor: 3 }, { rotulo: 'No-Gi', valor: 1 }]);
    const linhas = Array.from(el.querySelectorAll('table tbody tr'))
      .map((tr) => Array.from(tr.children).map((c) => c.textContent?.trim()).join(' '));
    expect(linhas).toEqual(['Gi 3', 'No-Gi 1']);
    expect(el.querySelector('table caption')?.textContent).toContain('Frequência');
  });

  it('horizontalUsaLarguraProporcional', () => {
    const el = montar([{ rotulo: 'Ativos', valor: 20 }, { rotulo: 'Inativos', valor: 5 }], 'horizontal');
    const larguras = Array.from(el.querySelectorAll<HTMLElement>('.linha .preenchimento')).map((d) => d.style.width);
    expect(larguras).toEqual(['100%', '25%']);
    expect(el.textContent).toContain('Inativos');
  });
});
