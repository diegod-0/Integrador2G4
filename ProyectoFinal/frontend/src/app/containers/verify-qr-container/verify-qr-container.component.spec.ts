import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { VerifyQrContainerComponent } from './verify-qr-container.component';
import { AdoptionService } from '../../services/adoption.service';

describe('VerifyQrContainerComponent (HU16 - Verificación Criptográfica QR)', () => {
  let fixture: ComponentFixture<VerifyQrContainerComponent>;
  let component: VerifyQrContainerComponent;
  let adoptionService: AdoptionService;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [VerifyQrContainerComponent],
      providers: [AdoptionService, provideRouter([])],
    }).compileComponents();

    fixture = TestBed.createComponent(VerifyQrContainerComponent);
    component = fixture.componentInstance;
    adoptionService = TestBed.inject(AdoptionService);
    fixture.detectChanges();
  });

  it('debe crearse correctamente con estado inicial vacío', () => {
    expect(component).toBeTruthy();
    expect(component.resultado()).toBeNull();
  });

  it('debe verificar un código QR válido y mostrar sello de autenticidad', () => {
    vi.spyOn(adoptionService, 'verificarCertificadoQr').mockReturnValue(
      of({
        valido: true,
        codigoCertificadoQr: 'CERT-RL-112233AABBCC',
        estadoCertificado: 'APROBADA',
        nombreAnimal: 'Rocky',
        especie: 'CANINO',
        nombreAlbergue: 'Albergue Huellitas de Miraflores',
        nombreAdoptante: 'Diego Claros',
        fechaSolicitud: new Date().toISOString(),
        mensajeVerificacion: 'Certificado oficial auténtico verificado bajo Ley N° 30407.',
      })
    );

    component.codigoInput = 'CERT-RL-112233AABBCC';
    component.verificar();
    fixture.detectChanges();

    expect(component.resultado()?.valido).toBe(true);
    const html = fixture.nativeElement as HTMLElement;
    expect(html.textContent).toContain('Certificado oficial válido');
    expect(html.textContent).toContain('Rocky');
  });
});
