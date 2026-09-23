package br.com.fastshop.gan.financeiro.service;

import br.com.fastshop.gan.comissoes.service.ReguaService;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import org.springframework.stereotype.Service;

/**
 * Determina se um título é "crédito de devolução elegível a liberação" — critério central e único
 * repetido em pelo menos 6 pontos do legado (`libera_credito.prg:496-498`,
 * `RetStatusCred`/`ganlib3.prg:48839-48841`, `LocalizaTcrec`, 3 pontos em `api-credit.prg`). Ver
 * docs-claude/business-rules/07a-contas-receber-liberacao-credito.md, seção "O que é um 'crédito'
 * neste contexto".
 *
 * <p><b>Ponto de validação humana já registrado na Fase 2</b>: as cópias desta regra espalhadas
 * pelo legado têm variações sutis de parênteses/precedência de {@code .and./.or.} que podem ou não
 * ser equivalentes em produção — esta reescrita unifica num único método, assumindo que a
 * intenção é a descrita abaixo; confirmar com o time antes de tratar como definitivo.
 *
 * <p>Regra: {@code RVAL < 0} e {@code !RBAIX} e {@code RUSERBX} vazio e {@code RDOCTIP} está em
 * ({@code _NOTADEVCREDITO} ∪ {@code _SERVICOSDEV} ∪ {@code _NFVENDA_CLI}) — a condição adicional
 * "{@code RVAL < 0}" citada junto de {@code _NFVENDA_CLI} no legado é redundante com a condição
 * externa já aplicada a todo o critério, então não é replicada como uma checagem separada aqui.
 */
@Service
public class CreditoElegibilidadeService {

    private final ReguaService regua;

    public CreditoElegibilidadeService(ReguaService regua) {
        this.regua = regua;
    }

    public boolean isElegivel(TituloReceber titulo) {
        if (titulo.getValor().signum() >= 0) {
            return false;
        }
        if (titulo.isBaixado()) {
            return false;
        }
        if (!titulo.isUsuarioBaixaVazio()) {
            return false;
        }
        String tipoDocumento = titulo.getTipoDocumento();
        return regua.contemValor("_NOTADEVCREDITO", tipoDocumento)
                || regua.contemValor("_SERVICOSDEV", tipoDocumento)
                || regua.contemValor("_NFVENDA_CLI", tipoDocumento);
    }
}
