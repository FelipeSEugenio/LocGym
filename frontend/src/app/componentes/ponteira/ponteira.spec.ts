import { TestBed } from '@angular/core/testing';
import { Ponteira } from './ponteira';

function montar(graus: number) {
  TestBed.configureTestingModule({ imports: [Ponteira] });
  const fixture = TestBed.createComponent(Ponteira);
  fixture.componentRef.setInput('graus', graus);
  fixture.detectChanges();
  return fixture.nativeElement as HTMLElement;
}

describe('Ponteira', () => {
  it('desenhaOsGrausEDescreveParaLeitorDeTela', () => {
    const el = montar(3);
    expect(el.querySelectorAll('.grau')).toHaveLength(3);
    expect(el.querySelector('[role="img"]')?.getAttribute('aria-label')).toBe('3 de 4 graus');
  });

  it('limitaOsGrausEntreZeroEQuatro', () => {
    expect(montar(-1).querySelectorAll('.grau')).toHaveLength(0);
    TestBed.resetTestingModule();
    const el = montar(7);
    expect(el.querySelectorAll('.grau')).toHaveLength(4);
    expect(el.querySelector('[role="img"]')?.getAttribute('aria-label')).toBe('4 de 4 graus');
  });
});
