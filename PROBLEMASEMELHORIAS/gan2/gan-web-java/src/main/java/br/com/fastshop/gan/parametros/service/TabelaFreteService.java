package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.parametros.domain.TabelaFrete;
import br.com.fastshop.gan.parametros.repository.TabelaFreteRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Resolve a {@link TabelaFrete} aplicável a um pedido — equivalente a {@code ExisteTabelaFrete()}
 * (`ganlib1.prg:81726-81786`). Ver
 * docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 1.1.
 *
 * <p>Cascata de busca em ordem de especificidade decrescente, aceitando o **primeiro** match (mesmo
 * que os 4 campos de percentual/mínimo estejam zerados — ver {@code CalcFreteService#vaiCobrarFrete}
 * para a decisão de cobrar ou não a partir do registro encontrado).
 */
@Service
public class TabelaFreteService {

    private final TabelaFreteRepository repository;

    public TabelaFreteService(TabelaFreteRepository repository) {
        this.repository = repository;
    }

    public Optional<TabelaFrete> buscar(Integer empresa, String filial, String tabela, String tipoTransporte) {
        Optional<TabelaFrete> exato = repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(
                empresa, filial, tabela, tipoTransporte);
        if (exato.isPresent()) {
            return exato;
        }
        Optional<TabelaFrete> filialCoringa = repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(
                empresa, TabelaFrete.CORINGA, tabela, tipoTransporte);
        if (filialCoringa.isPresent()) {
            return filialCoringa;
        }
        Optional<TabelaFrete> tabelaCoringa = repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(
                empresa, filial, TabelaFrete.CORINGA, tipoTransporte);
        if (tabelaCoringa.isPresent()) {
            return tabelaCoringa;
        }
        return repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(
                empresa, TabelaFrete.CORINGA, TabelaFrete.CORINGA, tipoTransporte);
    }
}
