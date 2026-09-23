package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.ContextoPisCofinsEntrada;
import br.com.fastshop.gan.fiscalentrada.domain.RegraPiscoent;
import br.com.fastshop.gan.fiscalentrada.domain.ResultadoPisCofins;
import br.com.fastshop.gan.fiscalentrada.repository.RegraPiscoentRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Cascata de fallback de PIS/COFINS na entrada — equivalente a
 * {@code RetCST_PIS_COFINS_Entradas()} (`ganlib3.prg:49891`). Ver
 * docs-claude/business-rules/10b-controle-st-nfse-piscofins-consignacao.md, seção 3.
 *
 * <p>A busca em {@code PISCOENT} testa, nesta ordem exata, as 8 combinações de valor exato vs.
 * curinga ({@code "TT"}) para linha/produto/tipo de movimento — CFOP e Suframa nunca têm
 * fallback. Como cada combinação é uma busca por chave exata (nunca duas casam ao mesmo tempo), a
 * ordem entre combinações do mesmo nível de especificidade não afeta o resultado hoje, mas é
 * preservada caractere por caractere em relação ao legado (ver decisão de design no README, ponto
 * de validação humana #6 da Fase 2).
 */
@Service
public class PisCofinsEntradaService {

    private static final String CST_SEM_CREDITO = "98";
    private static final String CST_PADRAO = "70";
    private static final BigDecimal ALIQUOTA_ZERO = BigDecimal.ZERO;

    private final RegraPiscoentRepository repository;

    public PisCofinsEntradaService(RegraPiscoentRepository repository) {
        this.repository = repository;
    }

    public ResultadoPisCofins determinar(ContextoPisCofinsEntrada ctx) {
        if (ctx.materiaPrimaOuBemComReducaoBaseNegativa() || ctx.notaOrigemBonificacao()) {
            return new ResultadoPisCofins(
                    CST_SEM_CREDITO, ALIQUOTA_ZERO, CST_SEM_CREDITO, ALIQUOTA_ZERO, "SEM_CREDITO_MP_BEM_OU_BONIFICACAO");
        }

        ResultadoPisCofins resultado = buscarNaCascata(ctx)
                .orElse(new ResultadoPisCofins(CST_PADRAO, ALIQUOTA_ZERO, CST_PADRAO, ALIQUOTA_ZERO, "PADRAO"));

        if (ctx.devolucaoEmFilialBlocoK()) {
            resultado = aplicarReclassificacaoBlocoK(resultado);
        }
        return resultado;
    }

    private Optional<ResultadoPisCofins> buscarNaCascata(ContextoPisCofinsEntrada ctx) {
        String linha = ctx.linhaProduto();
        String produto = ctx.codigoProduto();
        String tipoMov = ctx.tipoMovimento();
        String tt = RegraPiscoent.CURINGA;

        List<String[]> combinacoes = List.of(
                new String[] {linha, produto, tipoMov},
                new String[] {linha, produto, tt},
                new String[] {linha, tt, tipoMov},
                new String[] {tt, produto, tipoMov},
                new String[] {tt, produto, tt},
                new String[] {linha, tt, tt},
                new String[] {tt, tt, tipoMov},
                new String[] {tt, tt, tt});

        for (String[] combinacao : combinacoes) {
            Optional<RegraPiscoent> regra = repository.findByCfopAndLinhaAndProdutoAndTipoMovimentoAndSuframa(
                    ctx.cfop(), combinacao[0], combinacao[1], combinacao[2], ctx.suframa());
            if (regra.isPresent()) {
                RegraPiscoent r = regra.get();
                return Optional.of(new ResultadoPisCofins(
                        r.getCstPis(), r.getAliquotaPis(), r.getCstCofins(), r.getAliquotaCofins(), "TABELA"));
            }
        }
        return Optional.empty();
    }

    /** Ver seção 3.3: reclassificação de CST sobreposta ao resultado da tabela, para devolução em
     *  filiais Bloco K. Aplica-se igualmente a PIS e COFINS. */
    private ResultadoPisCofins aplicarReclassificacaoBlocoK(ResultadoPisCofins resultado) {
        return new ResultadoPisCofins(
                reclassificarBlocoK(resultado.cstPis()), resultado.aliquotaPis(),
                reclassificarBlocoK(resultado.cstCofins()), resultado.aliquotaCofins(),
                resultado.regra() + "_BLOCO_K");
    }

    private String reclassificarBlocoK(String cst) {
        return switch (cst) {
            case "01" -> "50";
            case "06", "04" -> "70";
            default -> cst;
        };
    }
}
