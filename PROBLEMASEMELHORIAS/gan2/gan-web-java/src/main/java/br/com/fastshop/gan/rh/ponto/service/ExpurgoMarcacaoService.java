package br.com.fastshop.gan.rh.ponto.service;

import br.com.fastshop.gan.rh.ponto.repository.MarcacaoRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Expurgo físico de marcações antigas — equivalente a {@code TAC_LimparMarcacoes}, que roda
 * **antes** de qualquer importação nova (`rhintegrator.prg:62-65`) e apaga permanentemente todo
 * registro de {@code RHPONTO} com mais de 30 dias, sem arquivamento prévio. Ver
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 1.2 e ponto de
 * validação humana #10 — a política de retenção de 30 dias é replicada tal como está no legado,
 * sem alteração, pendente de confirmação de requisito legal/trabalhista pelo time de negócio.
 */
@Service
public class ExpurgoMarcacaoService {

    public static final int DIAS_RETENCAO = 30;

    private final MarcacaoRepository repository;

    public ExpurgoMarcacaoService(MarcacaoRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public long expurgar(LocalDate hoje) {
        return repository.deleteByDataLessThanEqual(hoje.minusDays(DIAS_RETENCAO));
    }
}
