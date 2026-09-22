package br.com.fastshop.gan.trocas.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.trocas.domain.AvaliacaoProduto;
import br.com.fastshop.gan.trocas.domain.StatusFicha;
import br.com.fastshop.gan.trocas.domain.SubtipoTroca;
import br.com.fastshop.gan.trocas.domain.TipoFicha;
import br.com.fastshop.gan.trocas.domain.Troca;
import org.junit.jupiter.api.Test;

/**
 * Valida o motor de elegibilidade contra as regras documentadas em
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md — em especial as citadas como
 * mudanças recentes/oficiais do legado (bloqueio de cancelamento FBA, DMND0002177) e as
 * regras estruturais de prazo (CDC art. 49, 7/15/45 dias).
 */
class RegraElegibilidadeServiceTest {

    private final RegraElegibilidadeService service = new RegraElegibilidadeService();
    private static final ContextoAvaliacao CONTEXTO_NEUTRO =
            new ContextoAvaliacao(false, false, false, false, false, false, false);

    private Troca trocaBase(TipoFicha tipo, SubtipoTroca subtipo, int motivo) {
        Troca troca = new Troca();
        troca.setTipo(tipo);
        troca.setSubtipo(subtipo);
        troca.setMotivoCodigo(motivo);
        return troca;
    }

    @Test
    void cancelamentoDeNotaFiscalFbaENuncaPermitido() {
        Troca troca = trocaBase(TipoFicha.CANCELAMENTO, SubtipoTroca.CANCELAMENTO_ENTREGA_NESTA_UNIDADE, 1);
        troca.setNotaFiscalFba(true);

        ResultadoElegibilidade resultado = service.avaliar(troca, 0, CONTEXTO_NEUTRO);

        assertThat(resultado.bloqueado()).isTrue();
        assertThat(resultado.motivoBloqueio()).contains("FBA");
    }

    @Test
    void cancelamentoSoPermitidoPorArrependimentoCdc49() {
        Troca troca = trocaBase(TipoFicha.CANCELAMENTO, SubtipoTroca.CANCELAMENTO_ENTREGA_NESTA_UNIDADE, 6 /* erro de entrega */);

        ResultadoElegibilidade resultado = service.avaliar(troca, 0, CONTEXTO_NEUTRO);

        assertThat(resultado.bloqueado()).isTrue();
        assertThat(resultado.motivoBloqueio()).contains("Arrependimento (CDC Art. 49)");
    }

    @Test
    void arrependimentoDentroDoPrazoDeSeteDiasNaoBloqueiaPorPrazo() {
        Troca troca = trocaBase(TipoFicha.CANCELAMENTO, SubtipoTroca.CANCELAMENTO_ENTREGA_NESTA_UNIDADE, 1);

        ResultadoElegibilidade resultado = service.avaliar(troca, 7, CONTEXTO_NEUTRO);

        assertThat(resultado.bloqueado()).isFalse();
    }

    @Test
    void arrependimentoAposSeteDiasEBloqueado() {
        Troca troca = trocaBase(TipoFicha.CANCELAMENTO, SubtipoTroca.CANCELAMENTO_ENTREGA_NESTA_UNIDADE, 1);

        ResultadoElegibilidade resultado = service.avaliar(troca, 8, CONTEXTO_NEUTRO);

        assertThat(resultado.bloqueado()).isTrue();
        assertThat(resultado.motivoBloqueio()).contains("7 dias");
    }

    @Test
    void mercadoriaNaoRetiradaExigeNfDoMesmoDia() {
        Troca troca = trocaBase(TipoFicha.TROCA, SubtipoTroca.TROCA_MERCADORIA_NAO_RETIRADA, 2);
        ContextoAvaliacao contextoNfAntiga =
                new ContextoAvaliacao(false, false, false, false, false, false, false);

        ResultadoElegibilidade resultado = service.avaliar(troca, 0, contextoNfAntiga);

        assertThat(resultado.bloqueado()).isTrue();
        assertThat(resultado.motivoBloqueio()).contains("mesmo dia");
    }

    @Test
    void mercadoriaNaoRetiradaNaoPodeSerParcial() {
        Troca troca = trocaBase(TipoFicha.TROCA, SubtipoTroca.TROCA_MERCADORIA_NAO_RETIRADA, 2);
        ContextoAvaliacao contextoParcial =
                new ContextoAvaliacao(false, false, false, true, true, false, false);

        ResultadoElegibilidade resultado = service.avaliar(troca, 0, contextoParcial);

        assertThat(resultado.bloqueado()).isTrue();
        assertThat(resultado.motivoBloqueio()).contains("parcial");
    }

    @Test
    void clienteQueJaUsouOProdutoNaoPodeAlegarErroDoLojista() {
        Troca troca = trocaBase(TipoFicha.TROCA, SubtipoTroca.TROCA_ENTREGA_NESTA_UNIDADE, 6 /* erro de entrega */);
        troca.getAvaliacao().setUsado(true);

        ResultadoElegibilidade resultado = service.avaliar(troca, 0, CONTEXTO_NEUTRO);

        assertThat(resultado.bloqueado()).isTrue();
        assertThat(resultado.motivoBloqueio()).contains("não pode ter usado");
    }

    @Test
    void listaCasamentoComColetaSempreBloqueada() {
        Troca troca = trocaBase(TipoFicha.TROCA, SubtipoTroca.TROCA_COM_COLETA, 2);
        ContextoAvaliacao contextoLc = new ContextoAvaliacao(true, true, false, false, false, false, false);

        ResultadoElegibilidade resultado = service.avaliar(troca, 5, contextoLc);

        assertThat(resultado.bloqueado()).isTrue();
        assertThat(resultado.motivoBloqueio()).contains("Lista de Casamento");
    }

    @Test
    void listaCasamentoNaLojaExigeRetiradaPorConvidados() {
        Troca troca = trocaBase(TipoFicha.TROCA, SubtipoTroca.TROCA_ENTREGA_NESTA_UNIDADE, 2);
        ContextoAvaliacao contextoSemConvidados = new ContextoAvaliacao(true, false, false, false, false, false, false);

        ResultadoElegibilidade resultado = service.avaliar(troca, 5, contextoSemConvidados);

        assertThat(resultado.bloqueado()).isTrue();
        assertThat(resultado.motivoBloqueio()).contains("convidados");
    }

    @Test
    void listaCasamentoNaLojaPermiteAte30Dias() {
        Troca troca = trocaBase(TipoFicha.TROCA, SubtipoTroca.TROCA_ENTREGA_NESTA_UNIDADE, 2);
        ContextoAvaliacao contextoOk = new ContextoAvaliacao(true, true, false, false, false, false, false);

        ResultadoElegibilidade resultado30 = service.avaliar(troca, 30, contextoOk);
        ResultadoElegibilidade resultado31 = service.avaliar(troca, 31, contextoOk);

        assertThat(resultado30.bloqueado()).isFalse();
        assertThat(resultado31.bloqueado()).isTrue();
    }

    @Test
    void checklistIncompletoFicaPendenteSemBloquear() {
        Troca troca = trocaBase(TipoFicha.DEVOLUCAO, SubtipoTroca.DEVOLUCAO_TROCA_NOTA_FISCAL, 3);
        // avaliacao vazia (não preenchida) — AvaliacaoProduto.isCompleta() == false

        ResultadoElegibilidade resultado = service.avaliar(troca, 1, CONTEXTO_NEUTRO);

        assertThat(resultado.bloqueado()).isFalse();
        assertThat(resultado.status()).isEqualTo(StatusFicha.EM_PROCESSO);
    }

    @Test
    void produtoAvariadoBloqueiaExcetoAvariaNoAtoDaRetirada() {
        Troca troca = trocaBase(TipoFicha.DEVOLUCAO, SubtipoTroca.DEVOLUCAO_TROCA_NOTA_FISCAL, 3);
        troca.setAvaliacao(avaliacaoCompleta());
        troca.getAvaliacao().setAvariado(true);

        ResultadoElegibilidade resultado = service.avaliar(troca, 1, CONTEXTO_NEUTRO);
        assertThat(resultado.bloqueado()).isTrue();
        assertThat(resultado.motivoBloqueio()).contains("avariado");

        // Motivo 34 = avaria no ato da retirada -> não bloqueia por avaria.
        troca.setMotivoCodigo(34);
        ResultadoElegibilidade resultadoExcecao = service.avaliar(troca, 1, CONTEXTO_NEUTRO);
        assertThat(resultadoExcecao.bloqueado()).isFalse();
    }

    @Test
    void produtoSemLacreCobraTaxaAdministrativaAberto() {
        Troca troca = trocaBase(TipoFicha.DEVOLUCAO, SubtipoTroca.DEVOLUCAO_TROCA_NOTA_FISCAL, 3);
        troca.setAvaliacao(avaliacaoCompleta());
        troca.getAvaliacao().setLacrado(false);

        ResultadoElegibilidade resultado = service.avaliar(troca, 1, CONTEXTO_NEUTRO);

        assertThat(resultado.bloqueado()).isFalse();
        assertThat(resultado.status()).isEqualTo(StatusFicha.ABERTO);
    }

    @Test
    void produtoSemEmbalagemCobraTaxaAdministrativaMinima() {
        Troca troca = trocaBase(TipoFicha.DEVOLUCAO, SubtipoTroca.DEVOLUCAO_TROCA_NOTA_FISCAL, 3);
        troca.setAvaliacao(avaliacaoCompleta());
        troca.getAvaliacao().setEmbalagemCompleta(false);

        ResultadoElegibilidade resultado = service.avaliar(troca, 1, CONTEXTO_NEUTRO);

        assertThat(resultado.bloqueado()).isFalse();
        assertThat(resultado.status()).isEqualTo(StatusFicha.SEM_EMBALAGEM);
    }

    @Test
    void produtoAbertoComMaisDe45DiasEBloqueadoDefinitivamente() {
        Troca troca = trocaBase(TipoFicha.DEVOLUCAO, SubtipoTroca.DEVOLUCAO_TROCA_NOTA_FISCAL, 3);
        troca.setAvaliacao(avaliacaoCompleta());
        troca.getAvaliacao().setLacrado(false);

        ResultadoElegibilidade resultado = service.avaliar(troca, 46, CONTEXTO_NEUTRO);

        assertThat(resultado.bloqueado()).isTrue();
        assertThat(resultado.motivoBloqueio()).contains("45 dias");
    }

    @Test
    void produtoLacradoComMaisDe45DiasCobraTributos() {
        Troca troca = trocaBase(TipoFicha.DEVOLUCAO, SubtipoTroca.DEVOLUCAO_TROCA_NOTA_FISCAL, 3);
        troca.setAvaliacao(avaliacaoCompleta());
        // lacrado=true (default da avaliacaoCompleta())

        ResultadoElegibilidade resultado = service.avaliar(troca, 46, CONTEXTO_NEUTRO);

        assertThat(resultado.bloqueado()).isFalse();
        assertThat(resultado.status()).isEqualTo(StatusFicha.LACRADO_MAIS_45_DIAS);
    }

    @Test
    void produtoCompletoLacradoEEmbaladoDentroDoPrazoELiberado() {
        Troca troca = trocaBase(TipoFicha.DEVOLUCAO, SubtipoTroca.DEVOLUCAO_TROCA_NOTA_FISCAL, 3);
        troca.setAvaliacao(avaliacaoCompleta());

        ResultadoElegibilidade resultado = service.avaliar(troca, 1, CONTEXTO_NEUTRO);

        assertThat(resultado.bloqueado()).isFalse();
        assertThat(resultado.status()).isEqualTo(StatusFicha.EM_PROCESSO);
    }

    private AvaliacaoProduto avaliacaoCompleta() {
        AvaliacaoProduto avaliacao = new AvaliacaoProduto();
        avaliacao.setLacrado(true);
        avaliacao.setEmbalagemCompleta(true);
        avaliacao.setCompleto(true);
        avaliacao.setAvariado(false);
        avaliacao.setUsado(false);
        return avaliacao;
    }
}
