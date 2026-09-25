package br.com.fastshop.gan.catalogo.service;

import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Exclusão de linha de preço por limites inválidos — equivalente a
 * {@code if bgerlim<=0 .or. bvenlim<=0} (`revetb.prg:196-203`): a linha é **excluída** de
 * {@code FTABPR} (não apenas marcada), com {@code buser := "DEL:revetb"} e log
 * {@code "...REVETB(2)"}. Ver docs-claude/business-rules/06c-custo-reposicao-preco.md, seção
 * "revetb.prg", item 6.
 */
@Service
public class ValidacaoLimitesPrecoRevetbService {

    private static final String USUARIO_EXCLUSAO = "DEL:revetb";

    public boolean deveExcluirLinha(BigDecimal precoGerenciaLimite, BigDecimal precoVendaLimite) {
        return precoGerenciaLimite.signum() <= 0 || precoVendaLimite.signum() <= 0;
    }

    /** {@code buser} gravado no registro excluído — usado só para log/auditoria, não é chave. */
    public String usuarioExclusao() {
        return USUARIO_EXCLUSAO;
    }
}
