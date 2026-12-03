# Plano de migração: PostgreSQL → MongoDB

Objetivo da Fase 2: trocar o PostgreSQL por um banco NoSQL equivalente (MongoDB) e ajustar a aplicação (requisições e consultas) para operar sobre ele, **mantendo o mesmo comportamento da API e do frontend**.

Branch de trabalho: `feature/mongodb`. O backend fica sem compilar entre as etapas 2 e 4, então essas etapas devem ser integradas juntas antes do merge em `main`.

---

## 1. Decisões de modelagem

### 1.1 Coleções

| Coleção    | Origem (SQL)                  | Como fica                                                              |
| ---------- | ----------------------------- | ---------------------------------------------------------------------- |
| `usuarios` | `usuario`                     | Documento próprio. `email` com índice único.                           |
| `clientes` | `cliente` + `endereco`        | `endereco` **embutido** (relação 1:1, sem vida própria).               |
| `produtos` | `produto`                     | Documento próprio.                                                     |
| `pedidos`  | `pedido` + `produto_pedido`   | `itens` **embutidos** (o pedido é o agregado; itens não existem sozinhos). |

As tabelas `endereco` e `produto_pedido` deixam de existir, assim como `EnderecoRepository` e `ProdutoPedidoRepository`.

### 1.2 Exemplos de documentos

```js
// clientes
{
  _id: ObjectId("..."),
  usuarioId: ObjectId("..."),
  nome: "Mercado Bom Preço",
  cnpj: "12345678000190",
  telefone: "47999990000",
  email: "contato@bompreco.com",
  exigeNotaFiscal: true,
  ativo: true,
  endereco: { rua: "Rua A", numero: 100, bairro: "Centro", cidade: "Blumenau", estado: "SC", cep: "89010000" }
}

// pedidos
{
  _id: ObjectId("..."),
  usuarioId: ObjectId("..."),
  clienteId: ObjectId("..."),
  data: ISODate("2026-11-30"),
  valorTotal: NumberDecimal("350.00"),
  itens: [
    { produtoId: ObjectId("..."), nomeProduto: "Produto X", quantidade: 2, valorUnitario: NumberDecimal("100.00") },
    { produtoId: ObjectId("..."), nomeProduto: "Produto Y", quantidade: 1, valorUnitario: NumberDecimal("150.00") }
  ]
}
```

### 1.3 Regras gerais

- **Referências:** `usuarioId`, `clienteId` e `produtoId` são guardados como ids (sem `@DBRef`). Os dados relacionados são buscados explicitamente quando necessário (`findAllById` ou `$lookup`).
- **Snapshot no item do pedido:** `nomeProduto` e `valorUnitario` ficam gravados no item. Isso preserva o histórico da venda, mesmo se o produto for renomeado depois.
- **IDs:** passam de `Integer` (sequência) para `String` (ObjectId). É o padrão do MongoDB e exige ajustar DTOs, JWT e frontend (ver etapa 6).
  - *Alternativa, se a equipe preferir não mexer no frontend:* manter `Integer` usando uma coleção `contadores` com `findAndModify` (`$inc`). A recomendação é usar ObjectId.
- **Valores monetários:** `BigDecimal` com `@Field(targetType = FieldType.DECIMAL128)`, para não perder precisão.
- **Datas:** `LocalDate` é gravado como `Date`. Todas as consultas usam o mesmo conversor, então os filtros por período continuam consistentes.
- **Integridade referencial:** não existe FK nem `CASCADE`. As verificações (por exemplo, "cliente vinculado a pedido não pode ser excluído") e as exclusões em cascata passam a ser feitas no service.
- **Transações:** como o pedido virou um documento só, criar ou editar um pedido já é atômico. Para o `excluirConta` (que mexe em várias coleções), o Mongo roda como **replica set de um nó**, e o `@Transactional` continua funcionando com o `MongoTransactionManager`.

### 1.4 Índices

| Coleção    | Índice                          | Motivo                                          |
| ---------- | ------------------------------- | ----------------------------------------------- |
| `usuarios` | `{ email: 1 }` único            | login e e-mail duplicado                        |
| `clientes` | `{ usuarioId: 1, ativo: 1 }`    | listagens por usuário / ativos                  |
| `produtos` | `{ usuarioId: 1, ativo: 1 }`    | listagens por usuário / ativos                  |
| `pedidos`  | `{ usuarioId: 1, data: -1 }`    | listagem, filtros por período e dashboard       |
| `pedidos`  | `{ clienteId: 1 }`              | `existsByClienteId` e filtro por cliente        |
| `pedidos`  | `{ "itens.produtoId": 1 }`      | `existsByItensProdutoId` (bloquear exclusão)    |

---

## 2. Etapas e responsabilidades

Cada etapa tem um responsável principal e entregas verificáveis. As setas indicam dependência.

```
[1 Infra] ──> [2 Modelo] ──> [3 Repositórios/Consultas] ──> [4 Serviços] ──> [5 Dashboard]
                   │                                                │
                   └──────────────> [6 API/DTOs + Frontend] <───────┘
[7 Dados/Seed]  (pode começar junto com a 2, a partir do modelo da seção 1)
[8 Testes/Validação + Docs] (no final de tudo)
```

### Etapa 1: Infraestrutura e configuração ✅
**Responsável:** ________

- [x] `pom.xml`: remover `spring-boot-starter-data-jpa` e `postgresql`; adicionar `spring-boot-starter-data-mongodb`.
- [x] `application.yaml`: remover `datasource`/`jpa`; adicionar
  ```yaml
  spring:
    data:
      mongodb:
        uri: ${MONGODB_URI:mongodb://localhost:27017/gestao_pedidos?replicaSet=rs0&directConnection=true}
        auto-index-creation: true
  ```
- [x] `docker-compose.yml` na raiz com `mongo:8` rodando como replica set de um nó (`--replSet rs0`) e um healthcheck que faz o `rs.initiate()`.
- [x] Classe `MongoConfig` com:
  - o bean `MongoTransactionManager`;
  - os conversores de `BigDecimal` ↔ `Decimal128`, se o `@Field(targetType)` não cobrir tudo.

**Pronto quando:** a aplicação sobe, conecta no Mongo e o banco `gestao_pedidos` aparece no `mongosh`/Compass.

### Etapa 2: Modelo de domínio (documentos) ✅
**Responsável:** ________

- [x] `Usuario`: `@Document("usuarios")`, `String id`, `@Indexed(unique = true) email`.
- [x] `Cliente`: `@Document("clientes")`, `String usuarioId`, `Endereco endereco` embutido.
- [x] `Endereco`: vira uma classe simples, sem `@Entity` e sem `id`.
- [x] `Produto`: `@Document("produtos")`, `String usuarioId`, `valorBase` em `DECIMAL128`.
- [x] `Pedido`: `@Document("pedidos")`, `String usuarioId`, `String clienteId`, `List<ItemPedido> itens`, `@CompoundIndex(usuarioId, data)`.
- [x] `ItemPedido` (substitui `ProdutoPedido`): `produtoId`, `nomeProduto`, `quantidade`, `valorUnitario`, `calcularValorTotal()`.
- [x] Remover todas as anotações `jakarta.persistence.*`.
- [x] Referências (`usuarioId`, `clienteId`, `produtoId`) são `String` no Java, mas gravadas como ObjectId (`@Field(targetType = FieldType.OBJECT_ID)`), o que permite `$lookup` com o `_id` das outras coleções.

**Pronto quando:** as entidades compilam sem nenhum import de JPA.

### Etapa 3: Repositórios e consultas ✅
**Responsável:** ________

- [x] `JpaRepository<X, Integer>` → `MongoRepository<X, String>` em todos os repositórios.
- [x] Ajustar os métodos derivados (o nome do campo muda de `usuario.id` para `usuarioId`, mas a assinatura continua parecida):
  - `findAllByUsuarioId`, `findByUsuarioIdAndId`, `findAllByUsuarioIdAndAtivoIsTrue`;
  - `deleteAllByUsuarioId` deixa de precisar de `@Query`/`@Modifying`.
- [x] `PedidoRepository`: `existsByClienteId`, e o novo `existsByItensProdutoId` (substitui `ProdutoPedidoRepository.existsByProdutoId`).
- [x] Remover `ClienteRepository.findEnderecoIdsByUsuarioId`, que não é mais necessário.
- [x] Remover `EnderecoRepository` e `ProdutoPedidoRepository`.
- [x] Substituir `PedidoSpecification` (Criteria do JPA) por um repositório customizado `PedidoRepositoryCustom` + `PedidoRepositoryCustomImpl`, usando `MongoTemplate` + `Criteria`:
  ```java
  Criteria c = Criteria.where("usuarioId").is(usuarioId);
  if (dataInicial != null && dataFinal != null) c = c.and("data").gte(dataInicial).lte(dataFinal);
  if (clienteId != null) c = c.and("clienteId").is(clienteId);
  ```

**Pronto quando:** existe uma consulta Mongo equivalente para cada consulta SQL/JPQL usada hoje.

### Etapa 4: Serviços (regras de negócio) ✅
**Responsável:** ________

- [x] `PedidoService`
  - `salvar`: montar a lista `itens` em memória (validar produto, preencher `nomeProduto`), calcular `valorTotal` e fazer **um único** `save`.
  - `atualizar`: substituir/mesclar os itens dentro do documento (antes era `findByPedidoIdAndProdutoId` + `save` item a item) e recalcular o total.
  - `deletar`: um único `delete` (os itens saem junto).
  - `listarItens`: passa a retornar `pedido.getItens()`.
  - Manter a regra `validarItensDuplicados`.
- [x] `ClienteService`
  - Endereço salvo e atualizado junto com o cliente (remover o uso do `enderecoRepository`).
  - `deletar`: manter a verificação `pedidoRepository.existsByClienteId`.
- [x] `ProdutoService`: `deletar` passa a usar `pedidoRepository.existsByItensProdutoId`.
- [x] `UsuarioService.excluirConta`: `deleteAllByUsuarioId` em `pedidos`, `clientes` e `produtos`, e depois apagar o usuário, tudo dentro de `@Transactional` (com o `MongoTransactionManager`).
- [x] Auth/JWT (`JwtService`, `JwtAuthenticationFilter`, `UsuarioDetails`, `UsuarioDetailsService`, `UsuarioAutenticadoProvider`): o subject do token passa a ser o id `String`, então remover o `Integer.valueOf`.
- [x] `@Transactional` (do Spring) mantido só no `excluirConta`, que mexe em várias coleções. As demais operações gravam um único documento, que já é atômico no MongoDB.
- [x] `MongoConfig`: `BigDecimal` gravado como Decimal128 via `bigDecimal(BigDecimalRepresentation.DECIMAL128)`. O conversor manual era ignorado e o valor ia como texto.
- [x] Validado com um teste de ponta a ponta da API (37 verificações: CRUDs, regras de exclusão, dashboard, tipos gravados, uso de índice e exclusão de conta).

**Pronto quando:** o backend compila, sobe, e o CRUD completo funciona via Postman/Insomnia.

### Etapa 5: Dashboard (agregações) ✅
**Responsável:** ________

Hoje o `DashboardService` carrega os pedidos e agrega em Java, fazendo uma consulta de itens **por pedido** (problema N+1). A migração leva essas agregações para o banco, com o Aggregation Framework:

- [x] **Cards de resumo:** `$match` (usuário, período, cliente) → `$group { _id: null, faturamento: $sum valorTotal, pedidos: $sum 1, clientes: $addToSet clienteId }`. Roda para o período atual e para o anterior.
- [x] **Evolução:** `$match` → `$group` por `$dateToString` (`%Y-%m` ou `%Y-%m-%d`) somando `valorTotal`. O preenchimento dos dias/meses sem venda continua em Java (`gerarChavesPeriodo`).
- [x] **Últimos pedidos:** `$match` → `$sort { data: -1 }` → `$limit 10` → `$lookup` em `clientes` para pegar o nome.
- [x] **Top produtos:** `$match` → `$unwind "$itens"` → `$group` por `itens.produtoId` somando `quantidade` → `$sort` → `$limit 3`.
- [x] `clienteId` nos `@RequestParam` do `DashboardController` passa a ser `String`.
- [x] As agregações ficam em `dashboard/repository/DashboardRepository` (`MongoTemplate` + `Aggregation`); o `DashboardService` só resolve os períodos e monta as respostas. Cada método traz no Javadoc o pipeline equivalente no `mongosh`.
- [x] O filtro (usuário, período, cliente) foi extraído para `PedidoCriteria`, usado tanto por `buscarComFiltros` quanto pelas agregações.
- [x] Top produtos agrupa por `produtoId` e exibe o nome atual do produto (`$lookup` em `produtos`); se o produto não existir mais, usa o nome gravado no item. Empates de quantidade são desempatados por nome (antes dependiam da ordem de leitura dos pedidos).
- [x] Validado comparando, sobre o mesmo banco (dados do seed), a versão antiga (cálculo em Java) com a nova (agregações) em 7 combinações de filtro × 4 endpoints: nenhuma diferença de valores; só a ordem de produtos empatados mudou. O `$match` das agregações usa o índice `usuario_data`.

**Pronto quando:** os números do dashboard batem com os da versão PostgreSQL usando os mesmos dados.

### Etapa 6: Contrato da API (DTOs) e frontend ✅
**Responsável:** ________

Backend (feito junto com a etapa 4, necessário para compilar):
- [x] `Integer id` → `String id` em `ClienteResponse`, `ProdutoResponse`, `PedidoResponse`, `UltimoPedidoResponse`, `UsuarioResponse`, `ItemPedidoResponse`, `CriarPedidoRequest.clienteId` e `ItemPedidoRequest.produtoId`.
- [x] `EnderecoResponse`: remover o `id`.
- [x] `@PathVariable Integer id` → `String id` nos controllers.
- [x] O mapeamento entidade → DTO de pedido busca o nome do cliente (ou usa o resultado do `$lookup`).

Frontend (Angular):
- [x] Models: `id: number` → `id: string` (cliente, produto, pedido, dashboard, usuário), e também `clienteId`/`produtoId`.
- [x] Services: assinaturas `buscar/atualizar/deletar(id: string)`.
- [x] Remover o `Number(...)` dos `paramMap.get('id')` em `detalhe-cliente`, `editar-cliente`, `detalhe-pedido` e `editar-pedido`.
- [x] Componentes de formulário de pedido (`clienteId`, `produtoId: string | null`).
- [x] Exibição do número do pedido: pipe `codigoPedido` mostra os 6 últimos caracteres do ObjectId em maiúsculas (ex.: `#060B1B`) na lista de pedidos, no título do formulário e nos últimos pedidos do dashboard. Navegação e API continuam usando o id completo.
- [x] `ng build` sem erros.
- [ ] Navegar por todas as telas com o backend novo (ver roteiro na etapa 8).
- Observação: `backend/src/main/resources/static` tem um build antigo do frontend (do commit inicial, nunca atualizado). O frontend é servido pelo `ng serve` (porta 4200); se a equipe quiser servir pelo backend, gerar um novo build e substituir essa pasta.

**Pronto quando:** `ng build` passa e todas as telas funcionam navegando pelo app.

### Etapa 7: Migração dos dados (substituir o dump) ✅
**Responsável:** ________

- [x] Criar `dump/seed_gestao_pedidos.js` (script `mongosh`) com os mesmos dados de `dump_gestao_pedidos.sql`: usuário (senha já com hash bcrypt), clientes com endereço, produtos e pedidos com itens.
  - Os ids numéricos viram ObjectId; o script mapeia id antigo → ObjectId para montar as referências.
  - O endereço `id=1` do dump não pertence a nenhum cliente e não é migrado.
  - O script confere se o `valor_total` de cada pedido bate com a soma dos itens (todos batem).
  - Apaga as coleções antes de inserir, então pode ser executado mais de uma vez.
- [x] Definir no script os mesmos índices da seção 1.4, com os mesmos nomes que o Spring cria (assim não há conflito quando a aplicação sobe).
- [ ] Opcional: gerar também um `mongodump --archive` para restauração rápida.
- [x] `docker-compose.yml` monta a pasta `dump/` em `/dump` (somente leitura). Executar com:
  - Docker: `docker exec gestao-pedidos-mongo mongosh gestao_pedidos --quiet /dump/seed_gestao_pedidos.js`
  - mongosh local: `mongosh "mongodb://localhost:27017/gestao_pedidos?directConnection=true" dump/seed_gestao_pedidos.js`
  - No Git Bash, prefixar o comando Docker com `MSYS_NO_PATHCONV=1` (senão o caminho `/dump/...` é convertido para um caminho do Windows).
- [x] Validado: faturamento total 3.430,00, 5 pedidos com os mesmos clientes/itens/totais da Fase 1, nenhuma referência órfã, tipos corretos (Decimal128, Date, ObjectId), e a aplicação sobe e lê os dados pela API.

**Pronto quando:** o banco restaurado do seed mostra no app os mesmos dados da apresentação da Fase 1.

### Etapa 8: Validação e documentação ✅
**Responsável:** ________

- [x] Roteiro de teste manual em [`docs/ROTEIRO_TESTES.md`](ROTEIRO_TESTES.md), cobrindo:
  - cadastro, login e logout;
  - CRUD de cliente, produto e pedido;
  - bloqueios de exclusão (cliente/produto vinculados a pedido);
  - pedido com produto duplicado (deve ser rejeitado);
  - filtros do dashboard (com os valores esperados dos dados base);
  - exclusão de conta (não pode sobrar nenhum documento do usuário);
  - isolamento entre usuários.
- [ ] Executar o roteiro nas telas.
- [x] Comparar o dashboard com os valores da Fase 1 (feito na etapa 5).
- [x] Atualizar o `README.md`: tabela de tecnologias, pré-requisitos, as duas formas de subir o banco (Docker automático e importação do dump) com passo a passo, como voltar aos dados da apresentação, como gerar um novo dump, conexão pelo Compass e uso de outro MongoDB (`MONGODB_URI`).
- [x] `dump_gestao_pedidos.sql` movido para `docs/fase1/` (referência e origem dos dados base).
- [x] Removido `backend/src/main/resources/static`: build antigo do frontend (do commit inicial, nunca atualizado), que quebraria com os ids do MongoDB. O frontend é servido pelo `ng serve`.
- [x] Material para a apresentação: [`docs/CONSULTAS_SQL_MONGODB.md`](CONSULTAS_SQL_MONGODB.md), com cada consulta da aplicação em SQL e em MongoDB, além da comparação de modelo e índices.

---

## 3. Ordem sugerida de execução

1. **Etapa 1** (infra), que desbloqueia todo o resto.
2. **Etapas 2 + 3 + 4** juntas, num mesmo PR, porque o backend só volta a compilar quando as três estiverem prontas. A **Etapa 7** pode ser feita em paralelo, a partir do modelo da seção 1.
3. **Etapa 5** (dashboard) e **Etapa 6** (DTOs/frontend), em paralelo.
4. **Etapa 8**, a validação final, antes do merge em `main`.
