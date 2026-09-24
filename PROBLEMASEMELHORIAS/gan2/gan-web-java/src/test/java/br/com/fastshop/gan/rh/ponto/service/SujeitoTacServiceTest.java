package br.com.fastshop.gan.rh.ponto.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.rh.ponto.domain.CargoTac;
import br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac;
import br.com.fastshop.gan.rh.ponto.domain.TipoLiberacaoTac;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Valida a precedência filial → funcionário → cargo de {@code TAC_Funcionario_Sujeito}, incluindo
 * o comportamento "opt-in" (sem exceção nenhuma, ninguém está sujeito) e o cargo como palavra
 * final.
 */
class SujeitoTacServiceTest {

    private final SujeitoTacService service = new SujeitoTacService();
    private final LocalDate hoje = LocalDate.of(2026, 9, 24);

    private LiberacaoTac excecao(String filial, String cracha, boolean liberaTac) {
        LiberacaoTac l = new LiberacaoTac();
        l.setTipo(TipoLiberacaoTac.TAC);
        l.setFilial(filial);
        l.setCracha(cracha);
        l.setDataInicio(hoje.minusDays(1));
        l.setDataFim(hoje.plusDays(1));
        l.setLiberaTac(liberaTac);
        l.setDataConfig(LocalDateTime.now());
        l.setUsuarioConfig("teste");
        return l;
    }

    private CargoTac cargoSujeito() {
        CargoTac cargo = new CargoTac("VENDEDOR");
        cargo.setSujeitoTac(true);
        return cargo;
    }

    @Test
    void semNenhumaExcecaoNaoEstaSujeito() {
        boolean sujeito = service.determinar("01", hoje, List.of(), List.of(), cargoSujeito());

        assertThat(sujeito).isFalse();
    }

    @Test
    void excecaoDeFilialColocaSobControle() {
        boolean sujeito = service.determinar("01", hoje, List.of(excecao("01", null, true)), List.of(), cargoSujeito());

        assertThat(sujeito).isTrue();
    }

    @Test
    void excecaoDeFuncionarioSobrescreveAExcecaoDeFilial() {
        boolean sujeito = service.determinar("01", hoje, List.of(excecao("01", null, true)),
                List.of(excecao(null, "123", false)), cargoSujeito());

        assertThat(sujeito).isFalse();
    }

    @Test
    void ultimaExcecaoVigenteDeFuncionarioPrevalece() {
        boolean sujeito = service.determinar("01", hoje, List.of(excecao("01", null, true)),
                List.of(excecao(null, "123", true), excecao(null, "123", false)), cargoSujeito());

        assertThat(sujeito).isFalse();
    }

    @Test
    void cargoNaoSujeitoLiberaMesmoComExcecaoDeFilialAtiva() {
        CargoTac cargoNaoOperacional = new CargoTac("ADMIN");
        cargoNaoOperacional.setSujeitoTac(false);

        boolean sujeito = service.determinar("01", hoje, List.of(excecao("01", null, true)), List.of(), cargoNaoOperacional);

        assertThat(sujeito).isFalse();
    }

    @Test
    void semCargoInformadoNaoEstaSujeito() {
        boolean sujeito = service.determinar("01", hoje, List.of(excecao("01", null, true)), List.of(), null);

        assertThat(sujeito).isFalse();
    }
}
