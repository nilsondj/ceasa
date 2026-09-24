package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.domain.ContextoCobrancaFrete;
import br.com.fastshop.gan.parametros.domain.ResultadoCobrancaFrete;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Decide se o frete deve ser calculado para o pedido — equivalente ao portão de entrada de
 * {@code VrfFrete()} (`ganlib2.prg:7743-7970`). Ver
 * docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 1.4.
 */
@Service
public class DeterminacaoCobrancaFreteService {

    public ResultadoCobrancaFrete decidir(ContextoCobrancaFrete contexto) {
        if (contexto.condicaoPagamentoBndes()) {
            return ResultadoCobrancaFrete.criarIsentoBndes();
        }
        if (contexto.codigoFrete().transportadoraCobraNaEntrega()) {
            return ResultadoCobrancaFrete.transportadoraCobraNaEntrega(
                    "O frete sera cobrado do cliente pela transportadora no ato da entrega. "
                            + "Nao havera entrega por intermedio da FAST SHOP");
        }
        boolean calcularia = contexto.codigoFrete().fastShopCalculaECobra() && !contexto.retirada()
                && contexto.campoRetiradaPreenchido();
        if (!calcularia) {
            return ResultadoCobrancaFrete.criarNaoCalcula();
        }
        if (contexto.filialComEquipamentoFiscal()) {
            throw new RegraNegocioException("A venda com cobranca de frete nao e permitida em filiais "
                    + "com ECF/NFC-e/MFE/SAT! Favor direcionar o pedido para o CD.");
        }
        return ResultadoCobrancaFrete.criarCalcula();
    }

    /**
     * Equivalente à validação de {@code VrfFrete()} ao gravar: o operador não pode informar um
     * frete menor que o mínimo calculado pela tabela aplicável.
     */
    public void validarValorInformado(BigDecimal valorInformado, BigDecimal valorCalculado, boolean existeTabelaAplicavel) {
        if (existeTabelaAplicavel && valorInformado.compareTo(valorCalculado) < 0) {
            throw new RegraNegocioException("[ Valor para Frete Invalido ] Valor informado: " + valorInformado
                    + " Valor minimo: " + valorCalculado);
        }
    }
}
