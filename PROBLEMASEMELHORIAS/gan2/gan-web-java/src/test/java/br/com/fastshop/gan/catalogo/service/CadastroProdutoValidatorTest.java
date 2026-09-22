package br.com.fastshop.gan.catalogo.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.catalogo.domain.SolicitacaoCadastroProduto;
import br.com.fastshop.gan.catalogo.domain.ViolacaoCadastro;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Valida o subconjunto de regras de {@code MDM_valida_CadProd()} portado — ver
 * docs-claude/business-rules/06a-cadastro-produto-mat.md.
 */
class CadastroProdutoValidatorTest {

    private final CadastroProdutoValidator validator = new CadastroProdutoValidator();

    private SolicitacaoCadastroProduto solicitacaoValida() {
        return new SolicitacaoCadastroProduto(
                "EL", "1234", "FS", "000000000001", "7891234567895", "Produto Teste", "FS",
                "0", "N", "N", null,
                new BigDecimal("18"), new BigDecimal("5"), new BigDecimal("9.25"),
                "N", "N", 0, true);
    }

    @Test
    void solicitacaoCompletaENaoGeraViolacoes() {
        assertThat(validator.validar(solicitacaoValida())).isEmpty();
    }

    @Test
    void eanComTamanhoDiferenteDeTrezeEBloqueado() {
        SolicitacaoCadastroProduto s = comEan(solicitacaoValida(), "123456789012");
        List<ViolacaoCadastro> violacoes = validator.validar(s);
        assertThat(violacoes).extracting(ViolacaoCadastro::codigo).contains("0007");
    }

    @Test
    void substituidoSemProdutoSubstitutoEBloqueado() {
        SolicitacaoCadastroProduto base = solicitacaoValida();
        SolicitacaoCadastroProduto s = new SolicitacaoCadastroProduto(
                base.codigoLinha(), base.codigoTipo(), base.skuFabricante(), base.skuCodigo(),
                base.codigoEan(), base.nomeProduto(), base.codigoMarca(), base.origem(), base.nacionalidade(),
                "S", null, base.aliquotaIcms(), base.aliquotaIpi(), base.aliquotaPisCofins(),
                base.importadoSobEncomenda(), base.usaCaixaMaster(), base.quantidadeCaixasMaster(), base.ativo());

        List<ViolacaoCadastro> violacoes = validator.validar(s);
        assertThat(violacoes).extracting(ViolacaoCadastro::codigo).contains("0013");
    }

    @Test
    void aliquotaMaiorOuIgualACemEBloqueada() {
        SolicitacaoCadastroProduto base = solicitacaoValida();
        SolicitacaoCadastroProduto s = new SolicitacaoCadastroProduto(
                base.codigoLinha(), base.codigoTipo(), base.skuFabricante(), base.skuCodigo(),
                base.codigoEan(), base.nomeProduto(), base.codigoMarca(), base.origem(), base.nacionalidade(),
                base.substituido(), base.codigoProdutoSubstituto(), new BigDecimal("100"), base.aliquotaIpi(),
                base.aliquotaPisCofins(), base.importadoSobEncomenda(), base.usaCaixaMaster(),
                base.quantidadeCaixasMaster(), base.ativo());

        List<ViolacaoCadastro> violacoes = validator.validar(s);
        assertThat(violacoes).extracting(ViolacaoCadastro::codigo).contains("0019");
    }

    @Test
    void importadoSobEncomendaComNacionalidadeNacionalEBloqueadoRegraCruzada() {
        SolicitacaoCadastroProduto base = solicitacaoValida();
        SolicitacaoCadastroProduto s = new SolicitacaoCadastroProduto(
                base.codigoLinha(), base.codigoTipo(), base.skuFabricante(), base.skuCodigo(),
                base.codigoEan(), base.nomeProduto(), base.codigoMarca(), base.origem(), "N",
                base.substituido(), base.codigoProdutoSubstituto(), base.aliquotaIcms(), base.aliquotaIpi(),
                base.aliquotaPisCofins(), "S", base.usaCaixaMaster(), base.quantidadeCaixasMaster(), base.ativo());

        List<ViolacaoCadastro> violacoes = validator.validar(s);
        assertThat(violacoes).extracting(ViolacaoCadastro::codigo).contains("0104");
    }

    @Test
    void importadoSobEncomendaComIpiZeradoEBloqueadoRegraCruzada() {
        SolicitacaoCadastroProduto base = solicitacaoValida();
        SolicitacaoCadastroProduto s = new SolicitacaoCadastroProduto(
                base.codigoLinha(), base.codigoTipo(), base.skuFabricante(), base.skuCodigo(),
                base.codigoEan(), base.nomeProduto(), base.codigoMarca(), base.origem(), "I",
                base.substituido(), base.codigoProdutoSubstituto(), base.aliquotaIcms(), BigDecimal.ZERO,
                base.aliquotaPisCofins(), "S", base.usaCaixaMaster(), base.quantidadeCaixasMaster(), base.ativo());

        List<ViolacaoCadastro> violacoes = validator.validar(s);
        assertThat(violacoes).extracting(ViolacaoCadastro::codigo).contains("0105");
    }

    @Test
    void usaCaixaMasterSemNenhumaCaixaInformadaEBloqueado() {
        SolicitacaoCadastroProduto base = solicitacaoValida();
        SolicitacaoCadastroProduto s = new SolicitacaoCadastroProduto(
                base.codigoLinha(), base.codigoTipo(), base.skuFabricante(), base.skuCodigo(),
                base.codigoEan(), base.nomeProduto(), base.codigoMarca(), base.origem(), base.nacionalidade(),
                base.substituido(), base.codigoProdutoSubstituto(), base.aliquotaIcms(), base.aliquotaIpi(),
                base.aliquotaPisCofins(), base.importadoSobEncomenda(), "S", 0, base.ativo());

        List<ViolacaoCadastro> violacoes = validator.validar(s);
        assertThat(violacoes).extracting(ViolacaoCadastro::codigo).contains("0072");
    }

    @Test
    void maisDeOitoCaixasMasterEBloqueado() {
        SolicitacaoCadastroProduto base = solicitacaoValida();
        SolicitacaoCadastroProduto s = new SolicitacaoCadastroProduto(
                base.codigoLinha(), base.codigoTipo(), base.skuFabricante(), base.skuCodigo(),
                base.codigoEan(), base.nomeProduto(), base.codigoMarca(), base.origem(), base.nacionalidade(),
                base.substituido(), base.codigoProdutoSubstituto(), base.aliquotaIcms(), base.aliquotaIpi(),
                base.aliquotaPisCofins(), base.importadoSobEncomenda(), "S", 9, base.ativo());

        List<ViolacaoCadastro> violacoes = validator.validar(s);
        assertThat(violacoes).extracting(ViolacaoCadastro::codigo).contains("0108");
    }

    @Test
    void ativoNuloEBloqueado() {
        SolicitacaoCadastroProduto base = solicitacaoValida();
        SolicitacaoCadastroProduto s = new SolicitacaoCadastroProduto(
                base.codigoLinha(), base.codigoTipo(), base.skuFabricante(), base.skuCodigo(),
                base.codigoEan(), base.nomeProduto(), base.codigoMarca(), base.origem(), base.nacionalidade(),
                base.substituido(), base.codigoProdutoSubstituto(), base.aliquotaIcms(), base.aliquotaIpi(),
                base.aliquotaPisCofins(), base.importadoSobEncomenda(), base.usaCaixaMaster(),
                base.quantidadeCaixasMaster(), null);

        List<ViolacaoCadastro> violacoes = validator.validar(s);
        assertThat(violacoes).extracting(ViolacaoCadastro::codigo).contains("0110");
    }

    private SolicitacaoCadastroProduto comEan(SolicitacaoCadastroProduto base, String ean) {
        return new SolicitacaoCadastroProduto(
                base.codigoLinha(), base.codigoTipo(), base.skuFabricante(), base.skuCodigo(), ean,
                base.nomeProduto(), base.codigoMarca(), base.origem(), base.nacionalidade(), base.substituido(),
                base.codigoProdutoSubstituto(), base.aliquotaIcms(), base.aliquotaIpi(), base.aliquotaPisCofins(),
                base.importadoSobEncomenda(), base.usaCaixaMaster(), base.quantidadeCaixasMaster(), base.ativo());
    }
}
