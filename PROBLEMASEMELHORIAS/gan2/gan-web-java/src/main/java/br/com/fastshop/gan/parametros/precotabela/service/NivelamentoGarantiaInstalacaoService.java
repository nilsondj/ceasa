package br.com.fastshop.gan.parametros.precotabela.service;

import br.com.fastshop.gan.comissoes.service.ReguaService;
import br.com.fastshop.gan.parametros.precotabela.domain.TabelaPrecoItem;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

/**
 * "Igualando Garantias/Instalações em todas as tabelas com base na tabela 96" — equivalente aos
 * itens 2-3 de {@code rot_dir.prg}. Ver docs-claude/business-rules/08b-tabela-preco-celular.md,
 * seção "rot_dir.prg", itens 2-3.
 *
 * <p>Cria apenas a linha "existe" em {@code FTABPR} (bnum/bfilial/bcod + auditoria) — os demais
 * campos de preço ficam vazios, pressupondo que outro fluxo (ex. tela ou rajada de gravação de
 * preço, fora desta versão) calcula o preço depois. Não chama {@code RecalculoPrecoService}.
 */
@Service
public class NivelamentoGarantiaInstalacaoService {

    private static final String FILIAL_PADRAO = "00";
    private static final String TABELA_EXCLUIDA_GARANTIA = "82";

    private final ReguaService regua;

    public NivelamentoGarantiaInstalacaoService(ReguaService regua) {
        this.regua = regua;
    }

    /** Item 2 — filtra tabelas com encargo financeiro ({@code _encarg}) e a tabela {@code "82"}. */
    public boolean tabelaElegivelParaGarantia(String bnum) {
        return !regua.contemValor("_encarg", bnum) && !TABELA_EXCLUIDA_GARANTIA.equals(bnum);
    }

    /** Item 3 — instalação (prefixo {@code GI}/{@code GT}) não tem filtro de tabela. */
    public boolean tabelaElegivelParaInstalacao(String bnum) {
        return true;
    }

    public boolean ehProdutoDeGarantia(String bcod) {
        return regua.prefixoNaRegua("_garantia", bcod);
    }

    public boolean ehProdutoDeInstalacao(String bcod) {
        return bcod != null && (bcod.startsWith("GI") || bcod.startsWith("GT"));
    }

    public TabelaPrecoItem criarLinhaEmBranco(String bnum, String bcod, String usuarioOuJob) {
        TabelaPrecoItem item = new TabelaPrecoItem();
        item.setBnum(bnum);
        item.setBfilial(FILIAL_PADRAO);
        item.setBcod(bcod);
        item.setServico(true);
        item.setUsuarioUltimaAlteracao(usuarioOuJob);
        item.setDataUltimaAlteracao(LocalDateTime.now());
        return item;
    }
}
