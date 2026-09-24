package br.com.fastshop.gan.rh.ponto.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.rh.ponto.domain.Afastamento;
import br.com.fastshop.gan.rh.ponto.domain.CargoTac;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Valida a composição de {@code TAC_Sistema_Liberado}: sujeição → afastamento → consistência. */
class AcessoTacServiceTest {

    private static final LocalDate DATA = LocalDate.of(2026, 9, 24);
    private final AcessoTacService service = new AcessoTacService(new SujeitoTacService(), new ConsistenciaPontoService());

    @Test
    void naoSujeitoLiberaIncondicionalmente() {
        var resultado = service.verificarAcesso("01", DATA, 500, List.of(), List.of(), new CargoTac("X"),
                List.of(), List.of(), null, List.of());

        assertThat(resultado.liberado()).isTrue();
    }

    @Test
    void afastadoBloqueiaComPrioridadeSobreConsistencia() {
        CargoTac cargo = new CargoTac("VENDEDOR");
        cargo.setSujeitoTac(true);
        var excecaoFilial = excecaoFilial();
        Afastamento afastamento = new Afastamento();
        afastamento.setCracha("123");
        afastamento.setDataInicio(DATA.minusDays(1));
        afastamento.setDataFim(DATA.plusDays(1));

        var resultado = service.verificarAcesso("01", DATA, 500, List.of(excecaoFilial), List.of(), cargo,
                List.of(afastamento), List.of(), null, List.of());

        assertThat(resultado.liberado()).isFalse();
        assertThat(resultado.mensagemBloqueio()).contains("afastado");
    }

    @Test
    void sujeitoSemAfastamentoDelegaParaConsistencia() {
        CargoTac cargo = new CargoTac("VENDEDOR");
        cargo.setSujeitoTac(true);

        var resultado = service.verificarAcesso("01", DATA, 500, List.of(excecaoFilial()), List.of(), cargo,
                List.of(), List.of(), null, List.of());

        // parametros == null -> ConsistenciaPontoService libera sem checar nada
        assertThat(resultado.liberado()).isTrue();
    }

    private br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac excecaoFilial() {
        br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac l = new br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac();
        l.setTipo(br.com.fastshop.gan.rh.ponto.domain.TipoLiberacaoTac.TAC);
        l.setFilial("01");
        l.setDataInicio(DATA.minusDays(1));
        l.setDataFim(DATA.plusDays(1));
        l.setLiberaTac(true);
        l.setDataConfig(java.time.LocalDateTime.now());
        l.setUsuarioConfig("teste");
        return l;
    }
}
