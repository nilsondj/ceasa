package br.com.fastshop.gan.fiscalentrada.service;

import org.springframework.stereotype.Service;

/**
 * Equivalente à restrição de {@code ExRebPosFut()} (`gan_23f.prg:20776-20810`, comentário do
 * autor original "WDB CR3618"): **só o usuário que criou a posição ou um usuário master** pode
 * excluir fisicamente uma posição de rebate com vigência futura — mensagem literal "Essa ficha so
 * podera ser excluida por [usuario] ou por usuario MASTER.". Ver
 * docs-claude/business-rules/09b-custo-reposicao-rebate.md, seção 5.3.
 */
@Service
public class PermissaoExclusaoRebatePosService {

    public boolean podeExcluir(String usuarioCriador, String usuarioAtual, boolean usuarioAtualEhMaster) {
        return usuarioAtualEhMaster || usuarioCriador.equals(usuarioAtual);
    }
}
