package br.com.fastshop.gan.crm.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.crm.domain.AcaoPesquisaAnterior;
import br.com.fastshop.gan.crm.domain.CanalVenda;
import br.com.fastshop.gan.crm.domain.ConfiguracaoExtracao;
import br.com.fastshop.gan.crm.domain.FiltroPesquisaAnterior;
import br.com.fastshop.gan.crm.domain.RegistroCandidato;
import br.com.fastshop.gan.crm.domain.ResultadoFiltro;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Valida o motor de filtro de extração de marketing/CRM e as correções dos bugs 1/2/3/5/6
 * confirmados na Fase 2 (§1.2/§1.3) — ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md.
 */
class FiltroExtracaoServiceTest {

    private final FiltroExtracaoService service = new FiltroExtracaoService();

    private ConfiguracaoExtracao configuracaoBasica(Set<CanalVenda> canais) {
        return new ConfiguracaoExtracao(canais, true, List.of());
    }

    @Test
    void canalNaoSelecionadoEDescartadoComMotivo() {
        RegistroCandidato registro = new RegistroCandidato(CanalVenda.SITE, false, Map.of());

        ResultadoFiltro resultado = service.avaliar(registro, configuracaoBasica(Set.of(CanalVenda.LOJA)));

        assertThat(resultado.incluir()).isFalse();
        assertThat(resultado.motivoDescarte()).contains("Canal de venda");
    }

    @Test
    void correcaoBug1_canalAutomacaoPodeSerSelecionadoEIncluido() {
        RegistroCandidato registro = new RegistroCandidato(CanalVenda.AUTOMACAO, false, Map.of());

        ResultadoFiltro resultado = service.avaliar(registro, configuracaoBasica(Set.of(CanalVenda.AUTOMACAO)));

        assertThat(resultado.incluir()).isTrue();
    }

    @Test
    void correcaoBug3_vendaFuturaDescartadaQuandoFvfDesligadoIndependenteDoTipo() {
        // A checagem nao depende de TipoExtracao (E/F ou nao) — se aplica sempre.
        ConfiguracaoExtracao config = new ConfiguracaoExtracao(Set.of(CanalVenda.LOJA), false, List.of());
        RegistroCandidato registro = new RegistroCandidato(CanalVenda.LOJA, true, Map.of());

        ResultadoFiltro resultado = service.avaliar(registro, config);

        assertThat(resultado.incluir()).isFalse();
        assertThat(resultado.motivoDescarte()).contains("Venda futura");
    }

    @Test
    void vendaFuturaIncluidaQuandoFvfLigado() {
        ConfiguracaoExtracao config = new ConfiguracaoExtracao(Set.of(CanalVenda.LOJA), true, List.of());
        RegistroCandidato registro = new RegistroCandidato(CanalVenda.LOJA, true, Map.of());

        assertThat(service.avaliar(registro, config).incluir()).isTrue();
    }

    @Test
    void naoListarDescartaClienteQueRecebeuPesquisaDentroDoPeriodo() {
        FiltroPesquisaAnterior filtro = new FiltroPesquisaAnterior("PQ1", AcaoPesquisaAnterior.NAO_LISTAR,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
        ConfiguracaoExtracao config = new ConfiguracaoExtracao(Set.of(CanalVenda.LOJA), true, List.of(filtro));
        RegistroCandidato registro = new RegistroCandidato(CanalVenda.LOJA, false,
                Map.of("PQ1", LocalDate.of(2026, 1, 15)));

        ResultadoFiltro resultado = service.avaliar(registro, config);

        assertThat(resultado.incluir()).isFalse();
        assertThat(resultado.motivoDescarte()).contains("Nao Listar");
    }

    @Test
    void naoListarIncluiClienteQueNaoRecebeuPesquisaNoPeriodo() {
        FiltroPesquisaAnterior filtro = new FiltroPesquisaAnterior("PQ1", AcaoPesquisaAnterior.NAO_LISTAR,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
        ConfiguracaoExtracao config = new ConfiguracaoExtracao(Set.of(CanalVenda.LOJA), true, List.of(filtro));
        RegistroCandidato registro = new RegistroCandidato(CanalVenda.LOJA, false, Map.of());

        assertThat(service.avaliar(registro, config).incluir()).isTrue();
    }

    @Test
    void correcaoBug2_listarIncluiSomenteQuemRecebeuPesquisaDentroDoPeriodo() {
        FiltroPesquisaAnterior filtro = new FiltroPesquisaAnterior("PQ1", AcaoPesquisaAnterior.LISTAR,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
        ConfiguracaoExtracao config = new ConfiguracaoExtracao(Set.of(CanalVenda.LOJA), true, List.of(filtro));

        RegistroCandidato recebeu = new RegistroCandidato(CanalVenda.LOJA, false,
                Map.of("PQ1", LocalDate.of(2026, 1, 15)));
        RegistroCandidato naoRecebeu = new RegistroCandidato(CanalVenda.LOJA, false, Map.of());

        // Sob a logica do legado (bug), o caso "recebeu dentro do periodo" seria DESCARTADO
        // (mesma condicao de "Nao Listar"). Aqui deve ser o oposto: incluido.
        assertThat(service.avaliar(recebeu, config).incluir()).isTrue();
        assertThat(service.avaliar(naoRecebeu, config).incluir()).isFalse();
    }

    @Test
    void correcaoBug5_filtroDePesquisasAnterioresSeAplicaMesmoSemTipoEspecialParaLOuO() {
        // Nao ha branch por TipoExtracao no ConfiguracaoExtracao/FiltroExtracaoService — o mesmo
        // filtro se aplica adotando a mesma configuracao, seja qual for a origem do registro
        // (equivalente aos tipos L/Lista de Casamento e O/Ocorrencias CRM do legado).
        FiltroPesquisaAnterior filtro = new FiltroPesquisaAnterior("PQ1", AcaoPesquisaAnterior.NAO_LISTAR,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
        ConfiguracaoExtracao config = new ConfiguracaoExtracao(
                Set.of(CanalVenda.LISTA_CASAMENTO), true, List.of(filtro));
        RegistroCandidato registro = new RegistroCandidato(CanalVenda.LISTA_CASAMENTO, false,
                Map.of("PQ1", LocalDate.of(2026, 1, 15)));

        assertThat(service.avaliar(registro, config).incluir()).isFalse();
    }

    @Test
    void correcaoBug6_motivoDeDescarteSempreInformado() {
        RegistroCandidato registro = new RegistroCandidato(CanalVenda.SITE, false, Map.of());

        ResultadoFiltro resultado = service.avaliar(registro, configuracaoBasica(Set.of(CanalVenda.LOJA)));

        assertThat(resultado.motivoDescarte()).isNotBlank();
    }

    @Test
    void registroIncluidoNaoTemMotivoDeDescarte() {
        RegistroCandidato registro = new RegistroCandidato(CanalVenda.LOJA, false, Map.of());

        ResultadoFiltro resultado = service.avaliar(registro, configuracaoBasica(Set.of(CanalVenda.LOJA)));

        assertThat(resultado.incluir()).isTrue();
        assertThat(resultado.motivoDescarte()).isNull();
    }

    @Test
    void multiplosFiltrosDePesquisaAnteriorTodosPrecisamPassar() {
        FiltroPesquisaAnterior naoListarPq1 = new FiltroPesquisaAnterior("PQ1", AcaoPesquisaAnterior.NAO_LISTAR,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
        FiltroPesquisaAnterior listarPq2 = new FiltroPesquisaAnterior("PQ2", AcaoPesquisaAnterior.LISTAR,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28));
        ConfiguracaoExtracao config = new ConfiguracaoExtracao(
                Set.of(CanalVenda.LOJA), true, List.of(naoListarPq1, listarPq2));

        // Passa no filtro PQ1 (nao recebeu) mas falha no PQ2 (deveria ter recebido, nao recebeu).
        RegistroCandidato registro = new RegistroCandidato(CanalVenda.LOJA, false, Map.of());

        ResultadoFiltro resultado = service.avaliar(registro, config);

        assertThat(resultado.incluir()).isFalse();
        assertThat(resultado.motivoDescarte()).contains("PQ2");
    }
}
