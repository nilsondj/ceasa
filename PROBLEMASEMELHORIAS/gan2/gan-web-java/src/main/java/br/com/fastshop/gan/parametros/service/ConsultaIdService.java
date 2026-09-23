package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.comissoes.service.ReguaService;
import br.com.fastshop.gan.parametros.domain.ContadorSequencia;
import br.com.fastshop.gan.parametros.domain.ParametroFilial;
import br.com.fastshop.gan.parametros.domain.TipoDocumentoId;
import br.com.fastshop.gan.parametros.repository.ContadorSequenciaRepository;
import br.com.fastshop.gan.parametros.repository.ParametroFilialRepository;
import org.springframework.stereotype.Service;

/**
 * Consulta somente-leitura do valor atual de um contador de identificador — equivalente a
 * {@code ConsultaId()} (`ganlib5.prg:19771-19842`). <b>Nunca incrementa nada</b>: usar
 * {@code GeradorIdService} para gerar um número novo. Ver
 * docs-claude/business-rules/08a-parametros-sparamto.md, seção "Achado central".
 */
@Service
public class ConsultaIdService {

    private final ParametroFilialRepository parametroFilialRepository;
    private final ContadorSequenciaRepository contadorSequenciaRepository;
    private final ReguaService regua;

    public ConsultaIdService(ParametroFilialRepository parametroFilialRepository,
                              ContadorSequenciaRepository contadorSequenciaRepository, ReguaService regua) {
        this.parametroFilialRepository = parametroFilialRepository;
        this.contadorSequenciaRepository = contadorSequenciaRepository;
        this.regua = regua;
    }

    public long consultarUltimoId(TipoDocumentoId tipo, Integer empresa, String filial) {
        if (usaSequence(tipo)) {
            return contadorSequenciaRepository.findByTipoAndFilial(tipo, filial)
                    .map(ContadorSequencia::getValor)
                    .orElse(0L);
        }
        ParametroFilial parametro = buscarParametroOuFalhar(empresa, filial);
        return parametro.getContador(tipo);
    }

    /** Equivalente a {@code IF at(cTabela, Regua("_SEQUENCES_INATIVAS")) = 0} — tipo NÃO está na
     *  lista de sequences inativas ⇒ usa o mecanismo novo (sequence). */
    boolean usaSequence(TipoDocumentoId tipo) {
        return !regua.contemValor("_SEQUENCES_INATIVAS", tipo.name());
    }

    ParametroFilial buscarParametroOuFalhar(Integer empresa, String filial) {
        return parametroFilialRepository.findByEmpresaAndFilial(empresa, filial)
                .orElseThrow(() -> new RegraNegocioException(
                        "Nao foi encontrado o registro dos parametros da filial " + filial + ". Avise o CPD..."));
    }
}
