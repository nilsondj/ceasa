package br.com.fastshop.gan.financeiro.service;

import br.com.fastshop.gan.financeiro.domain.AlcadaCredito;
import br.com.fastshop.gan.financeiro.domain.GerenciaTabelaFilial;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Equivalente a {@code TrazAlcadaCredito} (`libera_credito.prg:608-764`) — combina, por união,
 * duas fontes independentes de alçada: gerência de tabela de preço (`SGANGER`) e a régua
 * {@code _ALCADA_CREDITO}. Ver docs-claude/business-rules/07a-contas-receber-liberacao-credito.md,
 * seção "Quem pode liberar".
 */
@Service
public class AlcadaCreditoService {

    private static final String TABELA_ECOMMERCE = "92";
    private static final String TABELA_CORPORATIVO = "74";
    private static final String FILIAL_MATRIZ = "00";
    private static final String TABELA_LISTA_CASAMENTO = "LC";
    private static final String TODAS = "TT";

    /**
     * @param gerencias           linhas de {@code SGANGER} do usuário (ver nota de escopo em
     *                            {@link GerenciaTabelaFilial})
     * @param entradasAlcadaRegua valores já filtrados por login da régua {@code _ALCADA_CREDITO},
     *                            no formato {@code "TABELA-FILIAL"} (o prefixo {@code LOGIN-} é
     *                            responsabilidade de quem chama filtrar antes, já que a régua
     *                            guarda entradas de todos os usuários misturadas)
     * @param master              {@code GANSENHA->SNIVEL == "0"}
     * @param gerenteLojaNaoRegional {@code _gerenteLoja} e não está em {@code _gregional}
     */
    public AlcadaCredito calcularAlcada(List<GerenciaTabelaFilial> gerencias, List<String> entradasAlcadaRegua,
                                         boolean master, boolean gerenteLojaNaoRegional) {
        if (master || gerenteLojaNaoRegional) {
            return AlcadaCredito.irrestrita();
        }

        Set<String> tabelas = new HashSet<>();
        Set<String> filiais = new HashSet<>();

        for (GerenciaTabelaFilial gerencia : gerencias) {
            if (!gerencia.ativo()) {
                continue;
            }
            tabelas.add(gerencia.tabela());
            tabelas.add(TABELA_LISTA_CASAMENTO);
            if (TABELA_ECOMMERCE.equals(gerencia.tabela())) {
                filiais.add(TODAS);
            } else if (TABELA_CORPORATIVO.equals(gerencia.tabela())) {
                filiais.add(FILIAL_MATRIZ);
            } else {
                filiais.add(gerencia.filial());
            }
        }

        for (String entrada : entradasAlcadaRegua) {
            String[] partes = entrada.split("-", 2);
            if (partes.length != 2) {
                continue;
            }
            String tabela = partes[0];
            String filial = partes[1];
            if (TODAS.equals(tabela)) {
                tabelas.clear();
                tabelas.add(TODAS);
            } else if (!tabelas.contains(TODAS)) {
                tabelas.add(tabela);
            }
            if (TODAS.equals(filial)) {
                filiais.clear();
                filiais.add(TODAS);
            } else if (!filiais.contains(TODAS)) {
                filiais.add(filial);
            }
        }

        return new AlcadaCredito(Set.copyOf(tabelas), Set.copyOf(filiais));
    }

    /**
     * Equivalente a {@code VerificaAlcadaCredito} (`libera_credito.prg:532-594`) — a alçada é
     * checada pela tabela de preço da NF do crédito, não pela filial.
     */
    public boolean temAlcadaParaTabela(AlcadaCredito alcada, String tabelaDoTitulo) {
        return alcada.permiteTabela(tabelaDoTitulo);
    }
}
