package br.com.fastshop.gan.listacasamento.integracao.service;

import br.com.fastshop.gan.listacasamento.integracao.domain.RegistroStatusAf;

/**
 * Porta para o envio SOAP do evento de status de AF ao site — equivalente a
 * {@code sGeraXML()}/{@code SendWebService()} (`ganlib3.prg:47104-47472`), método
 * {@code InsertBillingAutorizationStatus} do serviço {@code WeddingServiceHost}. Ver
 * docs-claude/business-rules/11b-lista-casamento-integracao-site-servicos.md, seção 2.7.
 *
 * <p><b>Sem implementação nesta versão</b> — o endpoint (host/porta/credenciais) está hardcoded no
 * fonte legado (`ganlib3.prg:48054-48080`), sem tabela de parâmetros; externalizar essa configuração
 * é trabalho de infraestrutura fora do escopo deste levantamento (ver README). Diferente do legado,
 * que descarta o retorno de {@code GeraXML()} (achado 🔴 da Fase 2, §2.4), o contrato aqui **exige**
 * que a implementação real retorne o sucesso/falha efetivo do envio — é esse retorno que
 * {@code EnvioStatusAfService} usa para decidir se marca o registro como enviado ou tenta de novo.
 */
public interface SiteAfWebServiceClient {

    /** @return {@code true} somente se o site confirmou o recebimento dentro do timeout. */
    boolean enviar(RegistroStatusAf registro);
}
