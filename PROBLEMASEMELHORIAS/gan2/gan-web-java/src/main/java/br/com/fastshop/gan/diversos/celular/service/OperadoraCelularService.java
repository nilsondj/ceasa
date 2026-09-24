package br.com.fastshop.gan.diversos.celular.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.diversos.celular.domain.OperadoraCelular;
import br.com.fastshop.gan.diversos.celular.repository.OperadoraCelularRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Valida a operadora na importação de vendas de celular e calcula o markdown de comissão pós-pago
 * — equivalente a `FOPECEL->(DbSeek(cOperadora))` (`imp_celular.prg`) e ao cálculo `nMarkDownOper
 * := Round(FOPECEL->fmrgpos/100, 4)`. Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 6.
 *
 * <p><b>Correção estrutural deliberada</b>: o legado duplica literalmente esse mesmo cálculo em 5
 * pontos independentes de `lib_m1.prg` (linhas 3951-3952, 4119-4120, 4306-4307, 4582-4583,
 * 4764-4765) — um risco de inconsistência confirmado pela Fase 2 caso a regra precise mudar no
 * futuro (teria que ser replicada manualmente nos 5 pontos). Esta reescrita consolida o cálculo
 * num único método, {@link #calcularMarkdownPosPago}, eliminando a duplicação por construção.
 */
@Service
public class OperadoraCelularService {

    private final OperadoraCelularRepository repository;

    public OperadoraCelularService(OperadoraCelularRepository repository) {
        this.repository = repository;
    }

    public OperadoraCelular validarOperadora(String codigo) {
        return repository.findById(codigo)
                .orElseThrow(() -> new RegraNegocioException("Operadora de celular nao cadastrada: " + codigo));
    }

    public BigDecimal calcularMarkdownPosPago(OperadoraCelular operadora) {
        return operadora.getMargemPosPago()
                .divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
    }
}
