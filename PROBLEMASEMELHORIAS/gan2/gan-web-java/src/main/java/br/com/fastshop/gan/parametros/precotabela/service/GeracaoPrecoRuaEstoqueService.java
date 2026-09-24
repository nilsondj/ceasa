package br.com.fastshop.gan.parametros.precotabela.service;

import br.com.fastshop.gan.parametros.precotabela.domain.RuaEstoque;
import br.com.fastshop.gan.parametros.precotabela.domain.TabelaPrecoItem;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

/**
 * Criação e expurgo de linhas de {@code FTABPR} nas sub-tabelas de posição física de estoque
 * ("ruas" 75/76/77) — equivalente às partes 2 e 3 de {@code gertb_mp.prg}. Ver
 * docs-claude/business-rules/08b-tabela-preco-celular.md, seção "gertb_mp.prg", itens 2-3.
 *
 * <p><b>Fora desta versão</b> (ver README): a parte 1 de {@code gertb_mp.prg} (garantia de
 * existência dos registros-cabeçalho de {@code FCADTAB} para as sub-tabelas 75/76/77 de cada
 * tabela de loja, via {@code CriaReg()}) — {@code FCADTAB} não é modelada nesta reescrita; e a
 * parte 4 (reconciliação 92→71/58/FI/PS duplicada de {@code confmatpr.prg}, ver
 * {@code SincronizacaoTabelaMestreService} para a versão que este módulo implementa).
 */
@Service
public class GeracaoPrecoRuaEstoqueService {

    private static final int DIAS_SEM_ALTERACAO_PARA_EXPURGO = 6;

    /**
     * Item 3 — o preço de uma rua nunca é calculado do zero, é sempre herdado por cópia integral
     * do registro {@code BFILIAL='00'} da mesma tabela, no momento em que passa a existir saldo
     * físico naquela rua. {@code rtabelae} **não** é chamada aqui (diferente de
     * {@code SincronizacaoTabelaMestreService}).
     */
    public TabelaPrecoItem criarPrecoRua(TabelaPrecoItem itemFilialPadrao, RuaEstoque rua) {
        TabelaPrecoItem copia = new TabelaPrecoItem();
        copia.setBnum(itemFilialPadrao.getBnum());
        copia.setBfilial(rua.getBfilial());
        copia.setBcod(itemFilialPadrao.getBcod());
        copia.setServico(itemFilialPadrao.isServico());
        copia.setPrecoEtiqueta(itemFilialPadrao.getPrecoEtiqueta());
        copia.setPrecoParcela2(itemFilialPadrao.getPrecoParcela2());
        copia.setPrecoParcela3(itemFilialPadrao.getPrecoParcela3());
        copia.setPrecoCalculado(itemFilialPadrao.getPrecoCalculado());
        copia.setMargem(itemFilialPadrao.getMargem());
        copia.setMargemLimite(itemFilialPadrao.getMargemLimite());
        copia.setMarkupGanho(itemFilialPadrao.getMarkupGanho());
        copia.setLimiteGanho(itemFilialPadrao.getLimiteGanho());
        copia.setLimiteGerencia(itemFilialPadrao.getLimiteGerencia());
        copia.setLimiteVenda(itemFilialPadrao.getLimiteVenda());
        copia.setLimitePreco(itemFilialPadrao.getLimitePreco());
        copia.setComissaoVendedor(itemFilialPadrao.getComissaoVendedor());
        copia.setAliquotaIcms(itemFilialPadrao.getAliquotaIcms());
        copia.setCondicaoPagamento(itemFilialPadrao.getCondicaoPagamento());
        copia.setUsuarioUltimaAlteracao("Sys.");
        copia.setDataUltimaAlteracao(LocalDateTime.now());
        return copia;
    }

    /**
     * Item 2 — só expurga (apagar fisicamente, não desativar) quando a última alteração é mais
     * antiga que {@code hoje - 6 dias} <b>e</b> não há saldo físico correspondente naquela rua. A
     * checagem de saldo ({@code QLOC}/{@code ESTOQLOC}) é resolvida pelo chamador (módulo Estoque).
     */
    public boolean deveExpurgar(TabelaPrecoItem itemRua, LocalDate hoje, boolean temSaldoFisico) {
        if (temSaldoFisico || itemRua.getDataUltimaAlteracao() == null) {
            return false;
        }
        LocalDate limite = hoje.minusDays(DIAS_SEM_ALTERACAO_PARA_EXPURGO);
        return itemRua.getDataUltimaAlteracao().toLocalDate().isBefore(limite);
    }
}
