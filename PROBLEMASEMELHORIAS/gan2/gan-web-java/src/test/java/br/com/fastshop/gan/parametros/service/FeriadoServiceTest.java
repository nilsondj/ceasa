package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.parametros.domain.Feriado;
import br.com.fastshop.gan.parametros.domain.FeriadoRegional;
import br.com.fastshop.gan.parametros.repository.FeriadoRegionalRepository;
import br.com.fastshop.gan.parametros.repository.FeriadoRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida as duas funções de feriado independentes do legado — equivalente a
 * {@code feriado()}/{@code eh_feriado()}/{@code retorna_dia_util()}.
 */
class FeriadoServiceTest {

    private FeriadoRepository feriadoRepository;
    private FeriadoRegionalRepository feriadoRegionalRepository;
    private FeriadoService service;

    @BeforeEach
    void setUp() {
        feriadoRepository = mock(FeriadoRepository.class);
        feriadoRegionalRepository = mock(FeriadoRegionalRepository.class);
        service = new FeriadoService(feriadoRepository, feriadoRegionalRepository);
    }

    @Test
    void feriadoCadastradoEmTferiadoRetornaTrue() {
        LocalDate data = LocalDate.of(2026, 6, 15);
        when(feriadoRepository.findByData(data)).thenReturn(Optional.of(new Feriado(data, "Aniversario da cidade")));

        assertThat(service.feriado(data)).isTrue();
    }

    @Test
    void feriadoNacionalFixoHardcodedRetornaTrueMesmoSemCadastro() {
        when(feriadoRepository.findByData(LocalDate.of(2026, 9, 7))).thenReturn(Optional.empty());

        assertThat(service.feriado(LocalDate.of(2026, 9, 7))).isTrue(); // Independencia
    }

    @Test
    void diaComumRetornaFalse() {
        when(feriadoRepository.findByData(LocalDate.of(2026, 6, 16))).thenReturn(Optional.empty());

        assertThat(service.feriado(LocalDate.of(2026, 6, 16))).isFalse();
    }

    @Test
    void ehFeriadoNacionalRecorrenteNaoExigeUfNemCidade() {
        FeriadoRegional nacional = new FeriadoRegional();
        nacional.setMes(6);
        nacional.setDia(24);
        when(feriadoRegionalRepository.findByMesAndDia(6, 24)).thenReturn(List.of(nacional));

        assertThat(service.ehFeriado(LocalDate.of(2026, 6, 24), null, null)).isTrue();
    }

    @Test
    void ehFeriadoEstadualSoContaQuandoUfBate() {
        FeriadoRegional estadual = new FeriadoRegional();
        estadual.setMes(7);
        estadual.setDia(9);
        estadual.setUf("SP");
        when(feriadoRegionalRepository.findByMesAndDia(7, 9)).thenReturn(List.of(estadual));

        assertThat(service.ehFeriado(LocalDate.of(2026, 7, 9), "SP", null)).isTrue();
        assertThat(service.ehFeriado(LocalDate.of(2026, 7, 9), "RJ", null)).isFalse();
        assertThat(service.ehFeriado(LocalDate.of(2026, 7, 9), null, null)).isFalse();
    }

    @Test
    void ehFeriadoMunicipalExigeUfECidade() {
        FeriadoRegional municipal = new FeriadoRegional();
        municipal.setMes(1);
        municipal.setDia(25);
        municipal.setUf("SP");
        municipal.setCidadeCodigo(7107);
        when(feriadoRegionalRepository.findByMesAndDia(1, 25)).thenReturn(List.of(municipal));

        assertThat(service.ehFeriado(LocalDate.of(2026, 1, 25), "SP", 7107)).isTrue();
        assertThat(service.ehFeriado(LocalDate.of(2026, 1, 25), "SP", 9999)).isFalse();
        assertThat(service.ehFeriado(LocalDate.of(2026, 1, 25), "SP", null)).isFalse();
    }

    @Test
    void ehFeriadoDeDataEspecificaSoValeNoAnoInformado() {
        FeriadoRegional pontoFacultativo = new FeriadoRegional();
        pontoFacultativo.setMes(12);
        pontoFacultativo.setDia(24);
        pontoFacultativo.setAno(2026);
        when(feriadoRegionalRepository.findByMesAndDia(12, 24)).thenReturn(List.of(pontoFacultativo));

        assertThat(service.ehFeriado(LocalDate.of(2026, 12, 24), null, null)).isTrue();
        assertThat(service.ehFeriado(LocalDate.of(2027, 12, 24), null, null)).isFalse();
    }

    @Test
    void retornaDiaUtilAvancaAtePassarFimDeSemanaEFeriado() {
        // sexta-feira 2026-01-02 é feriado (ECALEND); sabado/domingo seguem; cai na segunda 2026-01-05
        FeriadoRegional f = new FeriadoRegional();
        f.setMes(1);
        f.setDia(2);
        when(feriadoRegionalRepository.findByMesAndDia(1, 2)).thenReturn(List.of(f));
        when(feriadoRegionalRepository.findByMesAndDia(1, 3)).thenReturn(List.of());
        when(feriadoRegionalRepository.findByMesAndDia(1, 4)).thenReturn(List.of());
        when(feriadoRegionalRepository.findByMesAndDia(1, 5)).thenReturn(List.of());

        LocalDate resultado = service.retornaDiaUtil(LocalDate.of(2026, 1, 2), false, null, null);

        assertThat(resultado).isEqualTo(LocalDate.of(2026, 1, 5));
    }
}
