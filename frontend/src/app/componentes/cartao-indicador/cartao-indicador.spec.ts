import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CartaoIndicador } from './cartao-indicador';

describe('CartaoIndicador', () => {
  it('mostraTituloValorDetalheELink', () => {
    TestBed.configureTestingModule({ imports: [CartaoIndicador], providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(CartaoIndicador);
    fixture.componentRef.setInput('titulo', 'Inadimplentes');
    fixture.componentRef.setInput('valor', 5);
    fixture.componentRef.setInput('detalhe', 'R$ 900,00 em atraso');
    fixture.componentRef.setInput('link', '/admin/inadimplencia');
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    expect(el.textContent).toContain('Inadimplentes');
    expect(el.querySelector('.valor')?.textContent?.trim()).toBe('5');
    expect(el.textContent).toContain('R$ 900,00 em atraso');
    expect(el.querySelector('a')?.getAttribute('href')).toBe('/admin/inadimplencia');
  });

  it('semLinkNaoMostraAncora', () => {
    TestBed.configureTestingModule({ imports: [CartaoIndicador], providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(CartaoIndicador);
    fixture.componentRef.setInput('titulo', 'Check-ins hoje');
    fixture.componentRef.setInput('valor', 0);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('a')).toBeNull();
  });
});
