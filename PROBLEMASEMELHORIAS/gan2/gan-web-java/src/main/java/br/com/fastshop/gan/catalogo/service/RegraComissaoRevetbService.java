package br.com.fastshop.gan.catalogo.service;

import java.math.BigDecimal;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * A cascata de comissão hardcoded de {@code revetb.prg} (recálculo de {@code FTABPR}) — extraída
 * para configuração explícita e testável, em vez de `if/elseif` literais repetidos 3× no arquivo
 * original. Ver docs-claude/business-rules/06c-custo-reposicao-preco.md, seção "revetb.prg —
 * recálculo da tabela de preço de venda (FTABPR)", item 5 (`revetb.prg:119-143,405-430`).
 *
 * <p><b>Distinto, não harmonizado, de {@code RegraComissaoTabelaPrecoService}</b> (módulo
 * Preços/Frete/Parâmetros, `rtabelaE`) — a Fase 2 documenta essas como duas cópias semelhantes,
 * mas não confirmadas idênticas, da mesma cascata em arquivos diferentes: esta versão (`revetb`)
 * tem a exceção "linha AR, exceto tabela LC" que a leitura de `rtabelaE` não menciona; a versão
 * `rtabelaE` tem um bucket de 2% para "linha M1" que esta leitura de `revetb` não menciona. Cada
 * serviço replica exatamente o que sua própria fonte documenta — harmonizar as duas exigiria
 * confirmação do time de precificação sobre se a divergência é real ou lacuna de leitura.
 *
 * <p><b>Achado herdado, não resolvido aqui</b>: a Fase 2 não encontrou nenhuma trava de alçada
 * humana na aprovação de preço de `revetb.prg` — `baprov` é uma tag de auditoria automática, não
 * um gate (ver {@link TagAprovacaoPrecoRevetbService}). Confirmar com o time de negócio antes de
 * assumir que a formação de preço é 100% automática (já listado como achado 🔴 nos "Próximos
 * passos" do README, junto com `edifat.prg`/Financeiro e `rtabelaE`/Preços).
 */
@Service
public class RegraComissaoRevetbService {

    private static final String LINHA_AUTOMACAO = "AR";
    private static final String TABELA_LC = "LC";
    private static final Set<String> LINHAS_1_75 = Set.of("EL", "UT", "PR");
    private static final Set<String> TABELAS_0_5_SEMPRE = Set.of("68", "71", "72", "73", "LC", "PS");
    private static final Set<String> TABELAS_0_5_SE_FILIAL_71 = Set.of("58", "92", "FI");
    private static final Set<String> TABELAS_0_5_FIXO = Set.of("74", "AE");
    private static final String PREFIXO_S800 = "S800";
    private static final String FILIAL_71 = "71";

    /**
     * @param tabela        tabela de preço do item ({@code BNUM})
     * @param filial        sub-tabela/filial do item ({@code BFILIAL})
     * @param linhaProduto  linha de produto do cadastro ({@code MAT->MLINHA})
     * @param codigoProduto código do produto ({@code BCOD}/{@code MPROD})
     * @return percentual de comissão (0-100)
     */
    public BigDecimal calcular(String tabela, String filial, String linhaProduto, String codigoProduto) {
        if (LINHA_AUTOMACAO.equals(linhaProduto) && !TABELA_LC.equals(tabela)) {
            return new BigDecimal("1.5");
        }
        if (TABELAS_0_5_SEMPRE.contains(tabela)) {
            return new BigDecimal("0.5");
        }
        if (TABELAS_0_5_SE_FILIAL_71.contains(tabela)) {
            return FILIAL_71.equals(filial) ? new BigDecimal("0.5") : BigDecimal.ZERO;
        }
        if (TABELAS_0_5_FIXO.contains(tabela)) {
            return new BigDecimal("0.5");
        }
        if (codigoProduto != null && codigoProduto.startsWith(PREFIXO_S800)) {
            return new BigDecimal("3");
        }
        if (LINHAS_1_75.contains(linhaProduto)) {
            return new BigDecimal("1.75");
        }
        return BigDecimal.ONE;
    }
}
