package br.com.fastshop.gan.normativos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.normativos.domain.EstagioNorma;
import br.com.fastshop.gan.normativos.domain.NormaInterna;
import br.com.fastshop.gan.normativos.domain.SlotAprovador;
import br.com.fastshop.gan.normativos.domain.TipoNorma;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida o fluxo de aprovação de normativo interno e as correções dos 5 bugs confirmados na
 * Fase 2 (§8.4) — ver docs-claude/business-rules/10c-crm-correios-normativos-diversos.md.
 */
class AprovacaoNormaServiceTest {

    private final AprovacaoNormaService service = new AprovacaoNormaService();
    private NormaInterna norma;

    @BeforeEach
    void setUp() {
        norma = new NormaInterna();
        norma.setTipo(TipoNorma.CIRCULAR);
        norma.setAutor("fulano");
        norma.setEstagio(EstagioNorma.ELABORADA);
    }

    @Test
    void enviarParaExcelenciaOperacionalPeloAutorAvancaEstagio() {
        service.enviarParaExcelenciaOperacional(norma, "fulano");

        assertThat(norma.getEstagio()).isEqualTo(EstagioNorma.ENVIADA_EXCELENCIA_OPERACIONAL);
    }

    @Test
    void enviarParaExcelenciaOperacionalPorOutroUsuarioLancaExcecao() {
        assertThatThrownBy(() -> service.enviarParaExcelenciaOperacional(norma, "outro"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void enviarParaExcelenciaOperacionalForaDeElaboradaLancaExcecao() {
        norma.setEstagio(EstagioNorma.APROVADA);

        assertThatThrownBy(() -> service.enviarParaExcelenciaOperacional(norma, "fulano"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void encaminharParaAprovadoresTecnicosComSucesso() {
        norma.setEstagio(EstagioNorma.ENVIADA_EXCELENCIA_OPERACIONAL);

        service.encaminharParaAprovadoresTecnicos(norma, List.of("ana", "bruno"), true);

        assertThat(norma.getEstagio()).isEqualTo(EstagioNorma.AGUARDANDO_APROVADORES_TECNICOS);
        assertThat(norma.getAprovadores()).extracting(SlotAprovador::getNome).containsExactly("ana", "bruno");
    }

    @Test
    void encaminharSemPapelDeExcelenciaOperacionalLancaExcecao() {
        norma.setEstagio(EstagioNorma.ENVIADA_EXCELENCIA_OPERACIONAL);

        assertThatThrownBy(() -> service.encaminharParaAprovadoresTecnicos(norma, List.of("ana"), false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Orlando");
    }

    @Test
    void encaminharComMaisDeSeteAprovadoresLancaExcecao() {
        norma.setEstagio(EstagioNorma.ENVIADA_EXCELENCIA_OPERACIONAL);
        List<String> oito = List.of("a", "b", "c", "d", "e", "f", "g", "h");

        assertThatThrownBy(() -> service.encaminharParaAprovadoresTecnicos(norma, oito, true))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void encaminharComPosicaoVaziaSeguidaDePreenchidaLancaExcecao() {
        norma.setEstagio(EstagioNorma.ENVIADA_EXCELENCIA_OPERACIONAL);
        List<String> comGap = new java.util.ArrayList<>(List.of("ana", "", "bruno"));

        assertThatThrownBy(() -> service.encaminharParaAprovadoresTecnicos(norma, comGap, true))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void votarEmAprovadorNaoDesignadoLancaExcecao() {
        prepararEmAprovacao("ana", "bruno");

        assertThatThrownBy(() -> service.votar(norma, "carlos", true)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void votarForaDoEstagioCorretoLancaExcecao() {
        norma.setEstagio(EstagioNorma.ELABORADA);

        assertThatThrownBy(() -> service.votar(norma, "ana", true)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void todosAprovamComDatasPreenchidasAprovaANorma() {
        prepararEmAprovacao("ana", "bruno");
        norma.setDataVigencia(LocalDate.now().plusDays(10));
        norma.setDataDivulgacao(LocalDate.now().plusDays(5));

        service.votar(norma, "ana", true);
        service.votar(norma, "bruno", true);

        assertThat(norma.getEstagio()).isEqualTo(EstagioNorma.APROVADA);
    }

    @Test
    void todosAprovamSemDatasLancaExcecaoAoTentarFinalizarAprovacao() {
        prepararEmAprovacao("ana");

        assertThatThrownBy(() -> service.votar(norma, "ana", true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("falta data de divulgacao ou vigencia");
    }

    @Test
    void correcaoBugA_reprovacaoDoPrimeiroAprovadorNaoEMascaradaPorPendenteDoSegundo() {
        prepararEmAprovacao("ana", "bruno");

        service.votar(norma, "ana", false); // reprova; bruno ainda nao votou (pendente)

        assertThat(norma.getEstagio()).isEqualTo(EstagioNorma.ELABORADA); // reprovacao efetiva, nao mascarada
    }

    @Test
    void votoPendenteRestanteMantemNormaEmAguardandoAprovadores() {
        prepararEmAprovacao("ana", "bruno");

        service.votar(norma, "ana", true); // bruno ainda pendente

        assertThat(norma.getEstagio()).isEqualTo(EstagioNorma.AGUARDANDO_APROVADORES_TECNICOS);
    }

    @Test
    void correcaoBugB_mensagemDeReprovacaoUsaTipoCorretoParaBoletim() {
        norma.setTipo(TipoNorma.BOLETIM);
        prepararEmAprovacao("ana");
        service.votar(norma, "ana", false);

        String mensagem = service.mensagemResultado(norma);

        assertThat(mensagem).isEqualTo("Boletim Normativo recusada status EL");
    }

    @Test
    void mensagemDeAprovacaoUsaTipoCorretoParaCircular() {
        prepararEmAprovacao("ana");
        norma.setDataVigencia(LocalDate.now());
        norma.setDataDivulgacao(LocalDate.now());
        service.votar(norma, "ana", true);

        assertThat(service.mensagemResultado(norma)).isEqualTo("Circular Normativa aprovada status AP");
    }

    @Test
    void mensagemResultadoNulaQuandoAindaEmAndamento() {
        prepararEmAprovacao("ana", "bruno");
        service.votar(norma, "ana", true);

        assertThat(service.mensagemResultado(norma)).isNull();
    }

    @Test
    void correcaoBugC_reabrirParaNovaEdicaoLimpaTodosOsSeteSlots() {
        norma.setEstagio(EstagioNorma.APROVADA);
        for (int i = 1; i <= 7; i++) {
            norma.getAprovadores().add(new SlotAprovador("aprovador" + i));
        }

        service.reabrirParaNovaEdicao(norma, true);

        assertThat(norma.getAprovadores()).isEmpty();
        assertThat(norma.getVersao()).isEqualTo(2);
        assertThat(norma.getEstagio()).isEqualTo(EstagioNorma.ELABORADA);
    }

    @Test
    void reabrirSemAutorizacaoLancaExcecao() {
        norma.setEstagio(EstagioNorma.APROVADA);

        assertThatThrownBy(() -> service.reabrirParaNovaEdicao(norma, false))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void reabrirForaDeAprovadaLancaExcecao() {
        norma.setEstagio(EstagioNorma.ELABORADA);

        assertThatThrownBy(() -> service.reabrirParaNovaEdicao(norma, true))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void atualizarDatasSemAutorizacaoLancaExcecao() {
        norma.setEstagio(EstagioNorma.AGUARDANDO_APROVADORES_TECNICOS);

        assertThatThrownBy(() -> service.atualizarDatasVigenciaDivulgacao(
                norma, LocalDate.now(), LocalDate.now(), false)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void atualizarDatasComAmbasPreenchidasEDiferentesAtualiza() {
        norma.setEstagio(EstagioNorma.AGUARDANDO_APROVADORES_TECNICOS);
        norma.setDataVigencia(LocalDate.of(2026, 1, 1));
        norma.setDataDivulgacao(LocalDate.of(2026, 1, 5));

        service.atualizarDatasVigenciaDivulgacao(norma, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 5), true);

        assertThat(norma.getDataVigencia()).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(norma.getDataDivulgacao()).isEqualTo(LocalDate.of(2026, 2, 5));
    }

    @Test
    void correcaoBugD_vigenciaInalteradaNaoAtualizaMesmoComDivulgacaoDiferente() {
        // Sob a logica com bug do legado, a vigencia nova era comparada contra a divulgacao
        // antiga (valores quase sempre diferentes), entao essa atualizacao teria sido aplicada
        // incorretamente. Com a comparacao corrigida (vigencia nova x vigencia antiga), como a
        // vigencia nao mudou, a atualizacao NAO deve ocorrer.
        norma.setEstagio(EstagioNorma.AGUARDANDO_APROVADORES_TECNICOS);
        LocalDate vigenciaAntiga = LocalDate.of(2026, 1, 1);
        LocalDate divulgacaoAntiga = LocalDate.of(2026, 1, 5);
        norma.setDataVigencia(vigenciaAntiga);
        norma.setDataDivulgacao(divulgacaoAntiga);

        service.atualizarDatasVigenciaDivulgacao(norma, vigenciaAntiga, LocalDate.of(2026, 3, 1), true);

        assertThat(norma.getDataVigencia()).isEqualTo(vigenciaAntiga);
        assertThat(norma.getDataDivulgacao()).isEqualTo(divulgacaoAntiga);
    }

    @Test
    void atualizarDatasComValorNuloNaoFazNada() {
        norma.setEstagio(EstagioNorma.AGUARDANDO_APROVADORES_TECNICOS);
        norma.setDataVigencia(LocalDate.of(2026, 1, 1));

        service.atualizarDatasVigenciaDivulgacao(norma, null, LocalDate.of(2026, 2, 1), true);

        assertThat(norma.getDataVigencia()).isEqualTo(LocalDate.of(2026, 1, 1));
    }

    private void prepararEmAprovacao(String... aprovadores) {
        norma.setEstagio(EstagioNorma.ENVIADA_EXCELENCIA_OPERACIONAL);
        service.encaminharParaAprovadoresTecnicos(norma, List.of(aprovadores), true);
    }
}
