package br.com.fastshop.gan.catalogo.service;

import br.com.fastshop.gan.catalogo.domain.SolicitacaoCadastroProduto;
import br.com.fastshop.gan.catalogo.domain.ViolacaoCadastro;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Equivalente a {@code MDM_valida_CadProd()} (`libintegra.prg:11488`) — ver
 * docs-claude/business-rules/06a-cadastro-produto-mat.md, seção "Regras de validação de
 * cadastro (entrada MDM)". A própria Fase 2 recomenda basear o "Create/Update Product" do
 * sistema novo nesta função, não nas telas manuais legadas: desde ~2013/2014 o MDM
 * (Master Data Management) é a fonte de verdade do cadastro de produto, e as telas do GAN só
 * ficam ativas quando o MDM está desligado.
 *
 * <p><b>Escopo desta primeira versão</b> — um subconjunto representativo das ~30 regras do
 * legado, priorizando as estruturalmente mais importantes (chave, EAN, regras cruzadas):
 * códigos 0001-0013, 0019-0023, 0034, 0071-0072, 0103-0106, 0108, 0110. Não portadas: validação
 * de faixas de dimensão/peso (0024-0033, dependem de limites físicos não documentados com
 * precisão na Fase 2), categorias de seguro/garantia (0040/0041/0100/0101, dependem de tabelas
 * de cadastro `ECATSEG`/`ECATGAR` não modeladas nesta versão), e a checagem de duplicidade de
 * EAN entre sistemas (0102/0109, coberta por {@code CodigoBarrasService} em vez de aqui, já
 * que depende de estado persistido, não de validação pura de payload).
 */
@Service
public class CadastroProdutoValidator {

    private static final Set<String> ORIGENS_VALIDAS = Set.of("0", "1", "2", "3", "4", "5", "6", "7", "8");
    private static final int MAXIMO_CAIXAS_MASTER = 8;

    public List<ViolacaoCadastro> validar(SolicitacaoCadastroProduto solicitacao) {
        List<ViolacaoCadastro> violacoes = new ArrayList<>();

        exigirNaoVazio(violacoes, "0002", "Código da linha é obrigatório", solicitacao.codigoLinha());
        exigirTamanhoMaximo(violacoes, "0002", "Código da linha deve ter exatamente 2 caracteres",
                solicitacao.codigoLinha(), 2, true);

        exigirNaoVazio(violacoes, "0003", "Código do tipo é obrigatório", solicitacao.codigoTipo());
        exigirTamanhoMaximo(violacoes, "0003", "Código do tipo deve ter até 4 caracteres",
                solicitacao.codigoTipo(), 4, false);

        String sku = (solicitacao.skuFabricante() == null ? "" : solicitacao.skuFabricante())
                + (solicitacao.skuCodigo() == null ? "" : solicitacao.skuCodigo());
        exigirNaoVazio(violacoes, "0006", "SKU (fabricante+código) é obrigatório", sku);
        if (!sku.isBlank() && sku.length() > 14) {
            violacoes.add(new ViolacaoCadastro("0006", "SKU (fabricante+código) deve ter até 14 caracteres"));
        }

        if (solicitacao.codigoEan() == null || solicitacao.codigoEan().length() != 13) {
            violacoes.add(new ViolacaoCadastro("0007", "EAN é obrigatório e deve ter exatamente 13 caracteres"));
        }

        exigirNaoVazio(violacoes, "0008", "Nome do produto é obrigatório", solicitacao.nomeProduto());
        exigirTamanhoMaximo(violacoes, "0008", "Nome do produto deve ter até 30 caracteres",
                solicitacao.nomeProduto(), 30, false);

        exigirNaoVazio(violacoes, "0009", "Código da marca é obrigatório", solicitacao.codigoMarca());
        exigirTamanhoMaximo(violacoes, "0009", "Código da marca deve ter exatamente 2 caracteres",
                solicitacao.codigoMarca(), 2, true);

        if (solicitacao.origem() == null || !ORIGENS_VALIDAS.contains(solicitacao.origem())) {
            violacoes.add(new ViolacaoCadastro("0011", "Origem é obrigatória e deve estar entre \"0\" e \"8\""));
        }
        if (!"N".equals(solicitacao.nacionalidade()) && !"I".equals(solicitacao.nacionalidade())) {
            violacoes.add(new ViolacaoCadastro("0011", "Nacionalidade é obrigatória (\"N\" ou \"I\")"));
        }

        if (!"S".equals(solicitacao.substituido()) && !"N".equals(solicitacao.substituido())) {
            violacoes.add(new ViolacaoCadastro("0012", "Flag \"Substituído\" é obrigatório (\"S\"/\"N\")"));
        }
        if ("S".equals(solicitacao.substituido())
                && (solicitacao.codigoProdutoSubstituto() == null || solicitacao.codigoProdutoSubstituto().isBlank())) {
            violacoes.add(new ViolacaoCadastro("0013",
                    "Produto substituto é obrigatório quando \"Substituído\"=\"S\""));
        }

        exigirMenorQueCem(violacoes, "0019", "Alíquota de ICMS", solicitacao.aliquotaIcms());
        exigirMenorQueCem(violacoes, "0020", "Alíquota de IPI", solicitacao.aliquotaIpi());
        exigirMenorQueCem(violacoes, "0023", "Alíquota de PIS/COFINS", solicitacao.aliquotaPisCofins());

        if (!"S".equals(solicitacao.usaCaixaMaster()) && !"N".equals(solicitacao.usaCaixaMaster())) {
            violacoes.add(new ViolacaoCadastro("0034", "Flag \"usa caixa master\" é obrigatório (\"S\"/\"N\")"));
        }

        int qtdCaixas = solicitacao.quantidadeCaixasMaster() == null ? 0 : solicitacao.quantidadeCaixasMaster();
        boolean usaCaixaMaster = "S".equals(solicitacao.usaCaixaMaster());
        if (usaCaixaMaster && qtdCaixas == 0) {
            violacoes.add(new ViolacaoCadastro("0072", "Se usa caixa master, ao menos uma caixa master deve ser informada"));
        }
        if (!usaCaixaMaster && qtdCaixas > 0) {
            violacoes.add(new ViolacaoCadastro("0072", "Se não usa caixa master, nenhuma caixa master pode ser informada"));
        }
        if (qtdCaixas > MAXIMO_CAIXAS_MASTER) {
            violacoes.add(new ViolacaoCadastro("0108", "No máximo " + MAXIMO_CAIXAS_MASTER + " caixas master por produto"));
        }

        String importadoSobEncomenda = solicitacao.importadoSobEncomenda() == null || solicitacao.importadoSobEncomenda().isBlank()
                ? "N" : solicitacao.importadoSobEncomenda();
        if (!"S".equals(importadoSobEncomenda) && !"N".equals(importadoSobEncomenda)) {
            violacoes.add(new ViolacaoCadastro("0103", "Flag \"Importado sob encomenda\" deve ser \"S\"/\"N\""));
        }
        if ("S".equals(importadoSobEncomenda) && "N".equals(solicitacao.nacionalidade())) {
            violacoes.add(new ViolacaoCadastro("0104",
                    "Não pode ser \"Importado sob encomenda\"=\"S\" com Nacionalidade Nacional"));
        }
        if ("S".equals(importadoSobEncomenda) && solicitacao.aliquotaIpi() != null
                && solicitacao.aliquotaIpi().compareTo(BigDecimal.ZERO) == 0) {
            violacoes.add(new ViolacaoCadastro("0105",
                    "Se \"Importado sob encomenda\"=\"S\", a alíquota de IPI não pode ser 0"));
        }

        if (solicitacao.ativo() == null) {
            violacoes.add(new ViolacaoCadastro("0110", "Campo \"Ativo/Inativo\" é obrigatório"));
        }

        return violacoes;
    }

    private void exigirNaoVazio(List<ViolacaoCadastro> violacoes, String codigo, String mensagem, String valor) {
        if (valor == null || valor.isBlank()) {
            violacoes.add(new ViolacaoCadastro(codigo, mensagem));
        }
    }

    private void exigirTamanhoMaximo(List<ViolacaoCadastro> violacoes, String codigo, String mensagem,
                                      String valor, int tamanho, boolean exato) {
        if (valor == null) {
            return;
        }
        boolean invalido = exato ? valor.length() != tamanho : valor.length() > tamanho;
        if (invalido) {
            violacoes.add(new ViolacaoCadastro(codigo, mensagem));
        }
    }

    private void exigirMenorQueCem(List<ViolacaoCadastro> violacoes, String codigo, String nomeCampo, BigDecimal valor) {
        if (valor == null) {
            violacoes.add(new ViolacaoCadastro(codigo, nomeCampo + " é obrigatória"));
            return;
        }
        if (valor.compareTo(new BigDecimal("100")) >= 0) {
            violacoes.add(new ViolacaoCadastro(codigo, nomeCampo + " deve ser menor que 100"));
        }
    }
}
