package br.com.fastshop.gan.parametros.celular.service;

import br.com.fastshop.gan.parametros.celular.domain.PrecoCelular;
import br.com.fastshop.gan.parametros.celular.repository.PrecoCelularRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Segundo gatilho de desativação de preço de celular, independente da importação de arquivo —
 * equivalente ao trecho de {@code DadosNfCel()} (`ganlib2.prg:12306-12429`) que desativa todo
 * {@code FTABCEL} vinculado a um código de rebate quando o saldo daquele rebate ({@code
 * FREBCEL->RQTESALDO}) chega a zero. Ver
 * docs-claude/business-rules/08b-tabela-preco-celular.md, seção "Desativação adicional de FTABCEL
 * por esgotamento de rebate".
 *
 * <p><b>Fora de escopo desta versão</b>: o decremento do saldo de rebate em si e o restante de
 * {@code DadosNfCel()} (faturamento de venda de celular) — esta classe só cobre o gatilho de
 * desativação a partir do saldo já esgotado (informado por quem chama).
 */
@Service
public class DesativacaoPorRebateEsgotadoService {

    private final PrecoCelularRepository repository;

    public DesativacaoPorRebateEsgotadoService(PrecoCelularRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void desativarPorCodigoRebate(String codigoRebate) {
        for (PrecoCelular preco : repository.findByCodigoRebate(codigoRebate)) {
            preco.setAtivo(false);
            repository.save(preco);
        }
    }
}
