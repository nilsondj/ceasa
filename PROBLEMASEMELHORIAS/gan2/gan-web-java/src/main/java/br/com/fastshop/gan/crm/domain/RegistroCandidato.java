package br.com.fastshop.gan.crm.domain;

import java.time.LocalDate;
import java.util.Map;

/**
 * Uma transação candidata a entrar numa extração `EXTPESQ` — já resolvida pelo chamador a partir
 * da fonte de dados real ({@code VMBASE}/{@code FRSAID}/{@code LSTCOBS}/{@code CHAMADOCRM}, fora
 * de escopo aqui). Ver {@code FiltroExtracaoService}.
 *
 * @param canalVenda      canal da venda (equivalente a {@code cCanalVenda})
 * @param vendaFutura     {@code true} se a nota é de Venda Futura ({@code STIPDOC} em
 *                        {@code "VF"}/{@code "MF"})
 * @param datasRecebimentoPesquisasAnteriores para cada {@code idPesquisa} referenciado em algum
 *                        {@link FiltroPesquisaAnterior} da configuração, a data em que o cliente
 *                        recebeu aquela pesquisa anteriormente ({@code null}/ausente = nunca
 *                        recebeu)
 */
public record RegistroCandidato(
        CanalVenda canalVenda,
        boolean vendaFutura,
        Map<String, LocalDate> datasRecebimentoPesquisasAnteriores
) {
}
