package br.com.fastshop.gan.parametros.celular.service;

import br.com.fastshop.gan.parametros.celular.domain.SequenciaTecnicaFtabcel;
import br.com.fastshop.gan.parametros.celular.repository.SequenciaTecnicaFtabcelRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gera {@code PrecoCelular->codigoPlanoTecnico} ({@code CCODPLA}) — equivalente a
 * {@code aCertCCodPla(pegaid("ftabcel"))} (`ganlib4.prg:44617-44628`): incrementa uma sequência
 * técnica e trunca para os últimos 6 dígitos quando o número ultrapassa 6 dígitos.
 */
@Service
public class GeradorCodigoPlanoTecnicoService {

    private static final String CODIGO = "ftabcel";
    private static final int TAMANHO_MAXIMO = 6;

    private final SequenciaTecnicaFtabcelRepository repository;

    public GeradorCodigoPlanoTecnicoService(SequenciaTecnicaFtabcelRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public String gerar() {
        SequenciaTecnicaFtabcel sequencia = repository.findById(CODIGO).orElseGet(SequenciaTecnicaFtabcel::new);
        sequencia.setValor(sequencia.getValor() + 1);
        repository.save(sequencia);
        String codigo = String.valueOf(sequencia.getValor());
        return codigo.length() > TAMANHO_MAXIMO ? codigo.substring(codigo.length() - TAMANHO_MAXIMO) : codigo;
    }
}
