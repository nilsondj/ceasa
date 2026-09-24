package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.domain.FaturaFreteTransportadora;
import br.com.fastshop.gan.parametros.repository.FaturaFreteTransportadoraRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Efetivação da fatura de frete — equivalente ao trecho de confirmação de `trans1_1`
 * (`gan_5d.prg:39131-39327`) que gera o título a pagar (`TCTP`, tipo fixo {@code "FR"}) na
 * primeira efetivação, e só atualiza valor/usuário em reaberturas. Ver
 * docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 2.6.
 *
 * <p><b>Fora de escopo desta versão</b>: a geração real do título em {@code TCTP} e o lançamento
 * contábil (`pegaid("TCHAVESAP")`, `CONTAB_PRE`, `contabiliza`) — esta reescrita não modela um
 * módulo de contas a pagar/contabilidade; aqui só a transição de estado da fatura
 * (`tituloGerado`) é coberta. A sincronização com romaneio (`TFRETROM`) e o registro de Livro
 * Fiscal (`Reg_NF_Ent_LF`) também não são portados.
 */
@Service
public class GeracaoTituloFreteService {

    private final FaturaFreteTransportadoraRepository repository;

    public GeracaoTituloFreteService(FaturaFreteTransportadoraRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public boolean efetivar(FaturaFreteTransportadora fatura) {
        if (fatura.getDataEmissao() == null) {
            throw new RegraNegocioException("Entre com a data de emissao desta fatura");
        }
        boolean gerouNovoTitulo = !fatura.isTituloGerado();
        fatura.setTituloGerado(true);
        repository.save(fatura);
        return gerouNovoTitulo;
    }

    /** Preenche {@code TFEMISS} quando ainda vazia, exigida antes da efetivação. */
    public void confirmarDataEmissao(FaturaFreteTransportadora fatura, LocalDate dataEmissao) {
        if (fatura.getDataEmissao() == null) {
            fatura.setDataEmissao(dataEmissao);
        }
    }
}
