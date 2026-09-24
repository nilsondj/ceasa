package br.com.fastshop.gan.listacasamento.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Validações de cadastro de uma nova Lista de Casamento — equivalente a {@code CadNovaLst()}
 * (`lcasam.prg:3424-3929`). Ver
 * docs-claude/business-rules/11a-lista-casamento-ciclo-vida.md, seção 2.
 *
 * <p>A validação de CPF (algoritmo, existência em `SCADGER`, criação de cadastro novo se
 * necessário) é responsabilidade do módulo Cadastros — não replicada aqui.
 */
@Service
public class CriacaoListaCasamentoService {

    /**
     * @param cpfNoivoJaTemListaAberta {@code PermiteCadNoivosLC(cpfNoivo)} já resolvido por quem
     *                                  chama
     * @throws RegraNegocioException se os CPFs forem iguais, se qualquer um dos dois já tiver
     *         lista em aberto, ou se a data do casamento for inválida
     */
    public void validarCadastro(String cpfNoivo, String cpfNoiva, boolean cpfNoivoJaTemListaAberta,
                                 boolean cpfNoivaJaTemListaAberta, LocalDate dataCasamento, int diasLimite) {
        if (cpfNoivo != null && cpfNoivo.equals(cpfNoiva)) {
            throw new RegraNegocioException("Cpf do Noivo igual ao da Noiva !!");
        }
        if (cpfNoivoJaTemListaAberta) {
            throw new RegraNegocioException("CPF " + cpfNoivo + " ja possui lista em aberto!");
        }
        if (cpfNoivaJaTemListaAberta) {
            throw new RegraNegocioException("CPF " + cpfNoiva + " ja possui lista em aberto!");
        }
        validarDataCasamento(dataCasamento, diasLimite);
    }

    /**
     * @throws RegraNegocioException se a data não for estritamente futura ou exceder {@code
     *         diasLimite} dias a partir de hoje (régua {@code _DIAS_CADLC})
     */
    public void validarDataCasamento(LocalDate dataCasamento, int diasLimite) {
        LocalDate hoje = LocalDate.now();
        if (dataCasamento == null || !dataCasamento.isAfter(hoje)) {
            throw new RegraNegocioException("Data do casamento deve ser posterior a hoje");
        }
        if (dataCasamento.isAfter(hoje.plusDays(diasLimite))) {
            throw new RegraNegocioException(
                    "Data do casamento nao pode exceder " + diasLimite + " dias a partir de hoje");
        }
    }

    /** {@code BDTENCERRA} — sempre {@code dataCasamento + 10 dias}, não editável livremente. */
    public LocalDate calcularDataEncerramento(LocalDate dataCasamento) {
        return dataCasamento.plusDays(10);
    }
}
