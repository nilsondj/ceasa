package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalentrada.domain.ContextoImportacaoRps;
import br.com.fastshop.gan.fiscalentrada.domain.ResultadoImportacaoRps;
import br.com.fastshop.gan.fiscalentrada.domain.SituacaoNotaImportada;
import org.springframework.stereotype.Service;

/**
 * Processamento de uma linha de detalhe do arquivo de retorno de RPS/NFS-e da prefeitura —
 * equivalente a {@code NFEImportaSaoPaulo()} e demais prefeituras (`manut_rps.prg:840-1128`). Ver
 * docs-claude/business-rules/10b-controle-st-nfse-piscofins-consignacao.md, seção 2.3.
 *
 * <p><b>Comportamento preservado do legado, não corrigido aqui</b>: um único RPS com inscrição
 * municipal não cadastrada ou não localizado em {@code FNFSERV} aborta o processamento de todo o
 * restante do arquivo (as duas exceções lançadas aqui replicam exatamente esse comportamento —
 * quem chama, ao iterar as linhas do arquivo, deve parar no primeiro erro, igual ao legado). O
 * cancelamento automático da nota disparado pelo próprio arquivo de retorno, sem tela de
 * confirmação dedicada, também é preservado — ver decisão de design no README.
 */
@Service
public class ImportacaoRpsService {

    /**
     * @throws RegraNegocioException se a inscrição municipal do prestador não foi localizada, ou
     *         se o RPS de origem não foi encontrado em {@code FNFSERV}
     */
    public ResultadoImportacaoRps processarLinha(ContextoImportacaoRps ctx) {
        if (!ctx.inscricaoMunicipalPrestadorEncontrada()) {
            throw new RegraNegocioException(
                    "Inscricao Municipal do Prestador nao encontrada! Favor verificar arquivo de retorno.");
        }
        if (!ctx.rpsEncontrado()) {
            throw new RegraNegocioException("RPS do Tomador nao encontrado! Favor verificar arquivo de retorno.");
        }

        if (ctx.situacaoNota() == SituacaoNotaImportada.CANCELADA) {
            boolean dispararCancelamento = !ctx.notaJaCanceladaAntes();
            return new ResultadoImportacaoRps(dispararCancelamento, null, ctx.numeroNfse(), null);
        }
        return new ResultadoImportacaoRps(false, ctx.numeroNfse(), null, ctx.dataNfse());
    }
}
