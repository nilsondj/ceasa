package br.com.fastshop.gan.assistenciatecnica.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import br.com.fastshop.gan.assistenciatecnica.repository.FichaTecnicaRepository;
import org.springframework.stereotype.Service;

/**
 * Criação de ficha técnica — cobre as validações centrais comuns aos pontos de entrada manuais
 * ({@code NfVenda()}/{@code ProdutoSerie()}, `manut_eatec.prg:141-468`) e ao ponto de entrada
 * automático ({@code ass_tec()}, `ganlib2.prg:62609-63619`). Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seção 2.
 *
 * <p><b>Fora de escopo desta primeira versão</b>: as validações específicas de {@code ass_tec()}
 * que dependem de outros módulos não portados (checklist de troca `FTROCAS`, cálculo de custo
 * líquido `ACUSTRLQ` a partir de `EMOVIMTO`/`ERECOMP`, herança de doação) — ver Javadoc de
 * {@link FichaTecnica#isDoacaoSac()}. Esta classe cobre as duas validações centrais que se aplicam
 * a <b>todos</b> os pontos de entrada: duplicidade de número de série e o filtro anti-fraude de
 * série "fake".
 */
@Service
public class CriacaoFichaService {

    private final FichaTecnicaRepository fichaTecnicaRepository;
    private final GeraLogAtService geraLogAtService;

    public CriacaoFichaService(FichaTecnicaRepository fichaTecnicaRepository, GeraLogAtService geraLogAtService) {
        this.fichaTecnicaRepository = fichaTecnicaRepository;
        this.geraLogAtService = geraLogAtService;
    }

    /**
     * @throws RegraNegocioException se o número de série for inválido (padrão "fake") ou já
     *         existir uma ficha (arquivada ou não) para o mesmo produto+série
     */
    public FichaTecnica criar(Integer empresa, String filial, String codigoProduto, String numeroSerie,
                               String flag, String motivo, String usuario) {
        if (!isNumeroSerieValido(numeroSerie)) {
            throw new RegraNegocioException(
                    "O numero de serie informado nao e valido ! Nao podera existir numeros do tipo: "
                            + "12345, 111111, AAAAA.");
        }
        fichaTecnicaRepository.findByEmpresaAndFilialAndCodigoProdutoAndNumeroSerieAndArquivadaFalse(
                        empresa, filial, codigoProduto, numeroSerie)
                .ifPresent(f -> {
                    throw new RegraNegocioException("Ficha tecnica ja existente....");
                });
        fichaTecnicaRepository.findByEmpresaAndFilialAndCodigoProdutoAndNumeroSerieAndArquivadaTrue(
                        empresa, filial, codigoProduto, numeroSerie)
                .ifPresent(f -> {
                    throw new RegraNegocioException("Ficha tecnica ja existente em RESOLVIDOS....");
                });

        FichaTecnica ficha = new FichaTecnica();
        ficha.setEmpresa(empresa);
        ficha.setFilial(filial);
        ficha.setCodigoProduto(codigoProduto);
        ficha.setNumeroSerie(numeroSerie);
        ficha.setFlag(flag);
        ficha.setMotivo(motivo);

        // A ficha precisa de um id real antes de GeraLogAtService gravar o primeiro log: a linha
        // de log tem uma FK NOT NULL para a ficha, e uma entidade nunca salva não tem id (bug
        // real confirmado: criar ficha tecnica sempre quebrava, ver GeraLogAtService).
        fichaTecnicaRepository.save(ficha);
        geraLogAtService.registrarEvento(
                ficha, EventoFicha.FICHA_CRIADA, StatusFicha.AGUARDANDO_TRIAGEM, "Ficha tecnica criada", usuario);
        return fichaTecnicaRepository.save(ficha);
    }

    /** Equivalente a {@code valida_char()} — rejeita séries "fake": todos os caracteres iguais
     *  (ex. {@code "111111"}, {@code "AAAAA"}) ou sequência numérica simples ascendente/descendente
     *  (ex. {@code "12345"}). */
    boolean isNumeroSerieValido(String numeroSerie) {
        if (numeroSerie == null || numeroSerie.isBlank()) {
            return false;
        }
        String serie = numeroSerie.trim();
        if (serie.chars().distinct().count() == 1) {
            return false;
        }
        return !isSequenciaNumericaSimples(serie);
    }

    private boolean isSequenciaNumericaSimples(String serie) {
        if (!serie.chars().allMatch(Character::isDigit)) {
            return false;
        }
        boolean ascendente = true;
        boolean descendente = true;
        for (int i = 1; i < serie.length(); i++) {
            int anterior = serie.charAt(i - 1) - '0';
            int atual = serie.charAt(i) - '0';
            if (atual != anterior + 1) {
                ascendente = false;
            }
            if (atual != anterior - 1) {
                descendente = false;
            }
        }
        return ascendente || descendente;
    }
}
