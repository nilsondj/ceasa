package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.parametros.repository.FeriadoRegionalRepository;
import br.com.fastshop.gan.parametros.repository.FeriadoRepository;
import br.com.fastshop.gan.parametros.service.FeriadoService;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida {@code fValDiasParaCancNFS()}: prazo de cancelamento de NFS-e por município. */
class PrazoCancelamentoNfseServiceTest {

    private FeriadoService feriadoService;
    private PrazoCancelamentoNfseService service;

    @BeforeEach
    void setUp() {
        FeriadoRepository feriadoRepository = mock(FeriadoRepository.class);
        FeriadoRegionalRepository feriadoRegionalRepository = mock(FeriadoRegionalRepository.class);
        when(feriadoRepository.findByData(org.mockito.ArgumentMatchers.any())).thenReturn(Optional.empty());
        when(feriadoRegionalRepository.findByMesAndDia(org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt())).thenReturn(List.of());
        feriadoService = new FeriadoService(feriadoRepository, feriadoRegionalRepository);
        service = new PrazoCancelamentoNfseService(feriadoService);
    }

    @Test
    void diasCancZeroNuncaPermiteCancelamento() {
        Optional<LocalDate> resultado = service.calcularDataLimite(LocalDate.of(2026, 1, 10), 0);

        assertThat(resultado).isEmpty();
    }

    @Test
    void diasCanc99UsaFimDoMesDeEmissao() {
        LocalDate emissao = LocalDate.of(2026, 3, 10);

        Optional<LocalDate> resultado = service.calcularDataLimite(emissao, 99);

        assertThat(resultado).contains(emissao.with(TemporalAdjusters.lastDayOfMonth()));
    }

    @Test
    void prazoDentroDoMesmoMesNaoAjusta() {
        LocalDate emissao = LocalDate.of(2026, 3, 5);

        Optional<LocalDate> resultado = service.calcularDataLimite(emissao, 10);

        assertThat(resultado).contains(LocalDate.of(2026, 3, 15));
    }

    @Test
    void prazoQueCruzaMesAjustaParaUltimoDiaUtilDoMesDeEmissao() {
        LocalDate emissao = LocalDate.of(2026, 1, 20);

        Optional<LocalDate> resultado = service.calcularDataLimite(emissao, 15);

        LocalDate esperado = feriadoService.retornaDiaUtil(
                emissao.with(TemporalAdjusters.lastDayOfMonth()), true, "SP", null);
        assertThat(resultado).contains(esperado);
        assertThat(resultado.get().getMonth()).isEqualTo(emissao.getMonth());
    }

    @Test
    void prazoExpiradoQuandoHojeEhPosteriorADataLimite() {
        assertThat(service.prazoExpirado(LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 11))).isTrue();
        assertThat(service.prazoExpirado(LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 10))).isFalse();
    }
}
