package br.com.fastshop.gan.parametros.celular.service;

import br.com.fastshop.gan.parametros.celular.domain.LinhaImportacaoPlano;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Validação linha a linha do arquivo {@code cad_plano_celular_*.txt} — equivalente às checagens de
 * {@code Imp_Planos()} (`imp_celular.prg:178-236`). Mensagens literais preservadas. Ver
 * docs-claude/business-rules/08b-tabela-preco-celular.md, seção "Opção 1 — Imp_Planos()".
 */
@Service
public class ValidacaoImportacaoPlanoService {

    private static final Set<String> SIM_NAO = Set.of("S", "N");
    private static final Set<String> TIPOS_PLANO = Set.of("R", "O");
    private static final Set<String> MODALIDADES = Set.of("1", "2", "3", "4", "5", "6");
    private static final BigDecimal VALOR_PLANO_MAXIMO = new BigDecimal("9999999.99");

    public List<String> validarLinha(LinhaImportacaoPlano linha, boolean operadoraCadastrada) {
        List<String> erros = new ArrayList<>();

        if (linha.operadora() == null || linha.operadora().length() > 10) {
            erros.add("Operadora invalida: " + linha.operadora());
        } else if (!operadoraCadastrada) {
            erros.add("Operadora nao cadastrada: " + linha.operadora());
        }

        if (linha.codigoPlano() == null || linha.codigoPlano().isEmpty() || linha.codigoPlano().length() > 12) {
            erros.add("Codigo do Plano Invalido: " + linha.codigoPlano());
        }

        if (!SIM_NAO.contains(linha.planoAtivo())) {
            erros.add("Plano Ativo Invalido: " + linha.planoAtivo());
        }

        if (!TIPOS_PLANO.contains(linha.tipoPlano())) {
            erros.add("Tipo de Plano invalido: " + linha.tipoPlano());
        }

        if (!SIM_NAO.contains(linha.tecel())) {
            erros.add("TECEL invalido: " + linha.tecel());
        }

        if (!MODALIDADES.contains(linha.modalidade())) {
            erros.add("Modalidade invalida: " + linha.modalidade());
        }

        if (linha.valorPlano() == null || linha.valorPlano().signum() < 0
                || linha.valorPlano().compareTo(VALOR_PLANO_MAXIMO) > 0) {
            erros.add("Valor do Plano invalido: " + linha.valorPlano());
        }

        return erros;
    }
}
