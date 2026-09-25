package br.com.fastshop.gan.trocas.service;

import br.com.fastshop.gan.fiscalentrada.domain.TipoDocumentoEntrada;
import br.com.fastshop.gan.fiscalsaida.domain.TipoDocumentoFiscal;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * O tipo de documento da NF de devolução simplificada ("NF Série 2") é derivado do tipo de
 * documento da NF de venda original — equivalente ao mapeamento efetivo de {@code DigNFS2}
 * (`trocas.prg:453-1427`). Tipos de origem não mapeados bloqueiam a emissão com a mensagem
 * literal {@code "Tipo de NF nao previsto para devolucao !"}. Ver
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md, "Geração da NF de devolução/entrada".
 *
 * <p><b>Escopo</b>: cobre só o caminho de cliente não contribuinte (NF Série 2). O mapeamento
 * equivalente do caminho PJ contribuinte (`entradaPJ`, tabela {@code xtpOri}/{@code xtpNovo} de
 * `trocas.prg:5803-5804`) não está claramente extraído pela Fase 2 — a citação
 * ("DV→DV/RR/D5/RR/RR/N4/W2/W2/W4") lista os valores de destino sem pares origem→destino
 * inequívocos, então não é replicada aqui sem leitura dedicada do código-fonte (ver
 * {@code EmissaoFiscalDevolucaoService}).
 */
@Service
public class MapeamentoTipoDocumentoDevolucaoService {

    public Optional<TipoDocumentoEntrada> mapear(TipoDocumentoFiscal tipoDocumentoOrigem) {
        TipoDocumentoEntrada alvo = switch (tipoDocumentoOrigem) {
            case R5 -> TipoDocumentoEntrada.D5;
            case RM, RB, RU -> TipoDocumentoEntrada.RR;
            case VM -> TipoDocumentoEntrada.DV;
            case N3 -> TipoDocumentoEntrada.N4;
            case W1, W5 -> TipoDocumentoEntrada.W2;
            case W3 -> TipoDocumentoEntrada.W4;
            default -> null;
        };
        return Optional.ofNullable(alvo);
    }
}
