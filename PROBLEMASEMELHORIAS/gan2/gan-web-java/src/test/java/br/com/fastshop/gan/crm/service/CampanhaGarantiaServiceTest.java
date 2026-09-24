package br.com.fastshop.gan.crm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.crm.domain.CampanhaGarantia;
import br.com.fastshop.gan.crm.domain.StatusCampanhaGarantia;
import br.com.fastshop.gan.crm.repository.CampanhaGarantiaRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida a campanha de marketing vinculada a certificado de garantia — equivalente a
 * {@code GravaGY()}/{@code sCheckVigencia()}.
 */
class CampanhaGarantiaServiceTest {

    private CampanhaGarantiaRepository repository;
    private CampanhaGarantiaService service;

    @BeforeEach
    void setUp() {
        repository = mock(CampanhaGarantiaRepository.class);
        service = new CampanhaGarantiaService(repository);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(repository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void vendaEfetivadaComNotaVmEElegivel() {
        assertThat(service.deveGerarRegistro(StatusCampanhaGarantia.VENDA_EFETIVADA, "VM")).isTrue();
    }

    @Test
    void vendaEfetivadaComNotaRmEElegivel() {
        assertThat(service.deveGerarRegistro(StatusCampanhaGarantia.VENDA_EFETIVADA, "RM")).isTrue();
    }

    @Test
    void vendaEfetivadaSemNotaFiscalEElegivel() {
        assertThat(service.deveGerarRegistro(StatusCampanhaGarantia.VENDA_EFETIVADA, "999999")).isTrue();
    }

    @Test
    void vendaEfetivadaComOutroTipoDeDocumentoNaoEElegivel() {
        assertThat(service.deveGerarRegistro(StatusCampanhaGarantia.VENDA_EFETIVADA, "N1")).isFalse();
    }

    @Test
    void statusDiferenteDeVendaEfetivadaNuncaEElegivel() {
        assertThat(service.deveGerarRegistro(StatusCampanhaGarantia.VENDA_FUTURA, "VM")).isFalse();
        assertThat(service.deveGerarRegistro(StatusCampanhaGarantia.DEVOLUCAO_CANCELAMENTO, "VM")).isFalse();
    }

    @Test
    void registrarSempreZeraDataHoraEnvio() {
        CampanhaGarantia campanha = new CampanhaGarantia();
        campanha.setDataHoraEnvio(LocalDateTime.now());

        CampanhaGarantia salva = service.registrar(campanha);

        assertThat(salva.getDataHoraEnvio()).isNull();
    }

    @Test
    void expirarPorVigenciaMarcaComoDevolucaoCancelamentoEZeraEnvio() {
        CampanhaGarantia vencida = new CampanhaGarantia();
        vencida.setStatus(StatusCampanhaGarantia.VENDA_EFETIVADA);
        vencida.setDataTermino(LocalDate.of(2026, 1, 1));
        vencida.setDataHoraEnvio(LocalDateTime.now());
        when(repository.findByStatusAndDataTerminoLessThanEqual(StatusCampanhaGarantia.VENDA_EFETIVADA,
                LocalDate.of(2026, 3, 1))).thenReturn(List.of(vencida));

        List<CampanhaGarantia> expiradas = service.expirarPorVigencia(LocalDate.of(2026, 3, 1));

        assertThat(expiradas).hasSize(1);
        assertThat(vencida.getStatus()).isEqualTo(StatusCampanhaGarantia.DEVOLUCAO_CANCELAMENTO);
        assertThat(vencida.getDataHoraEnvio()).isNull();
    }

    @Test
    void semCampanhasVencidasRetornaListaVazia() {
        when(repository.findByStatusAndDataTerminoLessThanEqual(any(), any())).thenReturn(List.of());

        assertThat(service.expirarPorVigencia(LocalDate.now())).isEmpty();
    }
}
