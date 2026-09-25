package br.com.fastshop.gan.fiscalentrada.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Passo 2 do algoritmo de "quanto repor" — a quantidade sugerida {@code EDICPG.GQTDPEDEDI},
 * equivalente ao cálculo de {@code edifat.prg:140-183}. Ver
 * docs-claude/business-rules/09c-edi-reposicao-automatica.md, seção "O algoritmo completo de
 * cálculo de 'quanto repor'", Passo 2.
 *
 * <p><b>🔴 Achado não corrigido, replicado como está</b>: quando o produto tem
 * {@code EDISVEN.EQTVENDMED} preenchido (Passo 1, já projetado para {@code GDAY} dias), este
 * passo volta a dividir por {@code GDIASVENDA} e multiplicar por {@code GDAY} como se fosse venda
 * bruta do período — um possível duplo ajuste por {@code GDAY}. A Fase 2 marca isso como ponto de
 * validação humana com o time de supply antes de portar/corrigir; replicado literalmente aqui.
 */
@Service
public class QuantidadeSugeridaReposicaoService {

    /**
     * @param participaEdi                    {@code EDICPG.GOC}
     * @param diasCobertura                    {@code EDICPG.GDAY}
     * @param diasVendaParaCalculo             {@code EDICPG.GDIASVENDA}
     * @param totalVendaProjetadaComRuptura    soma de {@code EDISVEN.EQTVENDMED} (já ajustada por
     *                                         ruptura/sazonalidade) das linhas encontradas
     * @param totalVendaBruta                  soma de {@code EDISVEN.EQTE} bruto das linhas sem
     *                                         {@code EQTVENDMED}
     * @return {@code 0} quando {@code !participaEdi} ou {@code diasCobertura <= 0}
     */
    public BigDecimal calcular(boolean participaEdi, BigDecimal diasCobertura, BigDecimal diasVendaParaCalculo,
                                BigDecimal totalVendaProjetadaComRuptura, BigDecimal totalVendaBruta) {
        if (!participaEdi || diasCobertura.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        return totalVendaProjetadaComRuptura.add(totalVendaBruta)
                .divide(diasVendaParaCalculo, 10, RoundingMode.HALF_UP)
                .multiply(diasCobertura);
    }
}
