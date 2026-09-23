package br.com.fastshop.gan.comissoes.domain;

import java.math.BigDecimal;

/**
 * Saída da cascata {@code ComisProd()}.
 *
 * @param regra           identificador da regra da cascata que decidiu o resultado (para
 *                         auditoria/depuração — não existe equivalente explícito no legado, que só
 *                         retorna o número)
 * @param percentual       percentual aplicado, quando a regra é percentual; {@code null} quando a
 *                         regra é de valor fixo puro
 * @param valorComissao    valor final da comissão, já aplicado sobre {@code valor}/base do
 *                         conjunto — sempre presente, substitui a dupla semântica do parâmetro
 *                         {@code lSoComissao} do legado (que decidia se a função retornava a
 *                         "taxa de referência" ou o "valor calculado"): aqui ambos ficam
 *                         disponíveis, {@code percentual} para exibição e {@code valorComissao}
 *                         para o lançamento
 */
public record ResultadoComissaoServico(String regra, BigDecimal percentual, BigDecimal valorComissao) {
}
