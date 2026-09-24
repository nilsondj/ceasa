package br.com.fastshop.gan.parametros.celular.service;

import br.com.fastshop.gan.parametros.celular.domain.LinhaImportacaoPreco;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Validação linha a linha do arquivo {@code precos_celular_*.txt} — equivalente às checagens de
 * {@code Imp_PrecoCelPlanos()} (`imp_celular.prg:563-671`). Mensagens literais preservadas. Ver
 * docs-claude/business-rules/08b-tabela-preco-celular.md, seção "Opção 2 —
 * Imp_PrecoCelPlanos()".
 *
 * <p>A existência de tabela de venda ({@code FCADTAB}), produto ({@code MAT}/{@code ECADMAT}) e
 * condição de pagamento ({@code TCPG_VEN}) é resolvida por quem chama — essas tabelas não são
 * modeladas nesta reescrita (fora do escopo de Preços/Frete/Parâmetros).
 */
@Service
public class ValidacaoImportacaoPrecoService {

    private static final Set<String> SIM_NAO = Set.of("S", "N");
    private static final Set<String> MODALIDADES = Set.of("1", "2", "3", "4", "5", "6");
    private static final BigDecimal LIMITE_9_DIGITOS = new BigDecimal("999999999.99");

    public List<String> validarLinha(LinhaImportacaoPreco linha, boolean tabelaVendaCadastrada,
                                      boolean produtoCadastrado, boolean operadoraCadastrada,
                                      boolean planoCadastradoEmFcadcel, boolean condicaoPagamentoCadastrada) {
        List<String> erros = new ArrayList<>();

        if (linha.tabelaVenda() == null || linha.tabelaVenda().length() > 2) {
            erros.add("Tabela de Venda invalida: " + linha.tabelaVenda());
        } else if (!tabelaVendaCadastrada) {
            erros.add("Tabela de Venda nao cadastrada: " + linha.tabelaVenda());
        }

        if (linha.codigoProduto() == null || linha.codigoProduto().length() > 14) {
            erros.add("Codigo de Produto invalido: " + linha.codigoProduto());
        } else if (!produtoCadastrado) {
            erros.add("Produto nao cadastrado: " + linha.codigoProduto());
        }

        if (linha.operadora() == null || linha.operadora().length() > 10) {
            erros.add("Operadora invalida: " + linha.operadora());
        } else if (!operadoraCadastrada) {
            erros.add("Operadora nao cadastrada: " + linha.operadora());
        }

        if (linha.codigoPlano() == null || linha.codigoPlano().length() > 12) {
            erros.add("Codigo de Plano invalido: " + linha.codigoPlano());
        } else if (!planoCadastradoEmFcadcel) {
            erros.add("Codigo de Plano nao cadastrado: " + linha.codigoPlano());
        }

        if (linha.preco() == null || linha.preco().signum() <= 0 || linha.preco().compareTo(LIMITE_9_DIGITOS) > 0) {
            erros.add("Preco invalido: " + linha.preco());
        }

        if (linha.dataInicio() == null) {
            erros.add("Vigencia - Data de Inicio invalida: " + linha.dataInicio());
        }

        if (linha.dataFim() == null) {
            erros.add("Vigencia - Data de Termino invalida: " + linha.dataFim());
        } else if (linha.dataInicio() != null && linha.dataFim().isBefore(linha.dataInicio())) {
            erros.add("Vigencia - Data de Termino inferior a Data de Inicio: " + linha.dataFim());
        }

        if (linha.valorRebate() == null || linha.valorRebate().signum() < 0
                || linha.valorRebate().compareTo(LIMITE_9_DIGITOS) > 0) {
            erros.add("Valor do Rebate invalido: " + linha.valorRebate());
        }

        if (!SIM_NAO.contains(linha.ativo())) {
            erros.add("Preco Ativo Invalido: " + linha.ativo());
        }

        if (linha.condicaoPagamento() == null || linha.condicaoPagamento().length() > 2) {
            erros.add("Condicao de Pagamento invalida: " + linha.condicaoPagamento());
        } else if (!condicaoPagamentoCadastrada) {
            erros.add("Condicao de Pagamento nao cadastrada: " + linha.condicaoPagamento());
        }

        if (!MODALIDADES.contains(linha.modalidade())) {
            erros.add("Modalidade invalida: " + linha.modalidade());
        }

        return erros;
    }
}
