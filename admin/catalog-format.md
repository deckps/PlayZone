# PlayZone — fontes autorizadas

O painel administra catálogos JSON publicados pelos próprios distribuidores autorizados. Não interpreta páginas HTML nem contorna autenticação.

## Formato
Cada catálogo contém uma lista `games`. Cada item deve informar id, name, platform e license. O campo base contém os pacotes disponibilizados pelo titular, com directUrl HTTPS, sizeBytes e sha256. A URL deve apontar para o arquivo autorizado.

## Publicação
A configuração exportada pelo painel é local e não constitui publicação. A revisão e publicação devem ser feitas pelo administrador autenticado no repositório. Não inserir tokens ou senhas no JSON.

## Validação
Antes de publicar, verificar autorização de distribuição, identidade do fornecedor, HTTPS, tamanho e SHA-256. Não aceitar redirecionamentos para origens não aprovadas. O aplicativo deve preservar o catálogo anterior quando a atualização falhar.

## Estado
O painel está separado do APK. A integração de fontes e a instalação nativa ainda não estão implementadas.
