package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import org.springframework.stereotype.Service;

/**
 * Rotação automática de série fiscal ao esgotar o contador — equivalente a {@code GetNewSerie}
 * (`ganlib5.prg:59982-60010+`). Ver
 * docs-claude/business-rules/08a-parametros-sparamto.md, seção "Rotação automática de série
 * fiscal".
 */
@Service
public class RotacaoSerieService {

    private static final char DIGITO_LIMITE = '9';
    private static final char LETRA_APOS_DIGITO_LIMITE = 'A';

    /**
     * @return a próxima série na rotação: se o último caractere é {@code '9'}, vira {@code 'A'}
     *         mantendo o(s) caractere(s) anterior(es); senão, o último caractere é incrementado
     *         (ASCII+1) — exceto os dois mapeamentos hardcoded {@code "UN"->"U1"} e
     *         {@code "UM"->"UO"}, preservados idênticos ao legado (motivo não documentado no
     *         código-fonte original)
     * @throws RegraNegocioException se {@code serieAtual} for nula/vazia
     */
    public String proximaSerie(String serieAtual) {
        if (serieAtual == null || serieAtual.isEmpty()) {
            throw new RegraNegocioException("Serie atual nao pode ser vazia");
        }
        if ("UN".equals(serieAtual)) {
            return "U1";
        }
        if ("UM".equals(serieAtual)) {
            return "UO";
        }
        String prefixo = serieAtual.substring(0, serieAtual.length() - 1);
        char ultimo = serieAtual.charAt(serieAtual.length() - 1);
        char proximo = ultimo == DIGITO_LIMITE ? LETRA_APOS_DIGITO_LIMITE : (char) (ultimo + 1);
        return prefixo + proximo;
    }
}
