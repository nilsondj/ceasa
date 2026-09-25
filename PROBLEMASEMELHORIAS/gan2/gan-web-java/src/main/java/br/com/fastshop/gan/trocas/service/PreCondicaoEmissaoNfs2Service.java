package br.com.fastshop.gan.trocas.service;

import org.springframework.stereotype.Service;

/**
 * Bloqueios de pré-condição de {@code DigNFS2()} antes de emitir a NF Série 2 de devolução — só
 * verificado quando o subtipo é "com coleta" e o cliente não é contribuinte
 * ({@code verif_s2()}, `trocas.prg:395-439`). Ver
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md, "Geração da NF de devolução/entrada".
 */
@Service
public class PreCondicaoEmissaoNfs2Service {

    /**
     * @param ormExisteNaoCancelada             condicionada a existir uma ORM vinculada e não
     *                                           cancelada
     * @param nfs2ValidadaSefazOuContingencia    a NF S2 já emitida precisa ter sido validada no
     *                                           SEFAZ (ou estar em contingência) antes de servir
     *                                           de base para a devolução
     */
    public boolean podeEmitir(boolean ormExisteNaoCancelada, boolean nfs2ValidadaSefazOuContingencia) {
        return ormExisteNaoCancelada && nfs2ValidadaSefazOuContingencia;
    }
}
