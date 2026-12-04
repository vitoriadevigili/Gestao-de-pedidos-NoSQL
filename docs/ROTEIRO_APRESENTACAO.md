# Roteiro de apresentação: Fase 2 (MongoDB)

Vídeo de até **12 minutos**, em três partes:

1. Por que o MongoDB.
2. As principais alterações no código.
3. A aplicação funcionando.

Os detalhes técnicos de cada ponto estão em [`DIFERENCAS_POSTGRES_MONGODB.md`](DIFERENCAS_POSTGRES_MONGODB.md) e em [`CONSULTAS_SQL_MONGODB.md`](CONSULTAS_SQL_MONGODB.md).

## Visão geral

| Tempo | Bloco | Duração |
| --- | --- | --- |
| 0:00 – 0:30 | Abertura | 0:30 |
| 0:30 – 2:15 | 1. Por que o MongoDB | 1:45 |
| 2:15 – 3:30 | 2. Modelagem: de tabelas para documentos | 1:15 |
| 3:30 – 8:30 | 3. Principais alterações no código | 5:00 |
| 8:30 – 9:15 | 4. Subindo o banco: Docker e dump | 0:45 |
| 9:15 – 11:30 | 5. Demonstração | 2:15 |
| 11:30 – 12:00 | Conclusão | 0:30 |

## Preparação (antes de gravar)

- [ ] Banco zerado com os dados da apresentação: `docker compose down -v` e `docker compose up -d`.
- [ ] Backend e frontend rodando; aba do navegador na tela de login.
- [ ] MongoDB Compass conectado em `mongodb://localhost:27017/?directConnection=true`, na coleção `gestao_pedidos.pedidos`.
- [ ] IDE com as abas, na ordem da fala: `pom.xml`, `application.yaml`, `MongoConfig.java`, `Pedido.java`, `ItemPedido.java`, `PedidoRepository.java`, `PedidoCriteria.java`, `PedidoService.java`, `UsuarioService.java`, `DashboardRepository.java`, `pedido.model.ts`.
- [ ] [`DIFERENCAS_POSTGRES_MONGODB.md`](DIFERENCAS_POSTGRES_MONGODB.md) aberto, nas seções 2 e 3.
- [ ] Na demonstração, entrar com `teste@gmail.com` / `Teste123`.

---

## Abertura (0:00 – 0:30)

**Mostrar:** a tela de login da aplicação ou o README.

**Falar:**
- O que é o projeto: um sistema de gestão de pedidos, com clientes, produtos, pedidos e dashboard.
- O objetivo da Fase 2: trocar o PostgreSQL por um banco NoSQL, mantendo a aplicação igual para o usuário.
- Como o vídeo está dividido: a escolha do banco, as mudanças no código e, no fim, a aplicação funcionando.

> *"Na Fase 1 a aplicação usava PostgreSQL. Nesta fase, trocamos o banco pelo MongoDB e adaptamos o backend e o frontend para ele. Vamos mostrar por que escolhemos o MongoDB, o que mudou no código e, no final, a aplicação funcionando normalmente."*

## 1. Por que o MongoDB (0:30 – 2:15)

**Mostrar:** seção 2 do `DIFERENCAS_POSTGRES_MONGODB.md` (tabela de diferenças), ou um slide com os tópicos abaixo.

**Falar:**
- **O domínio é de documentos.** Um pedido com seus itens é um *agregado*: os itens não existem sozinhos e são sempre lidos e gravados junto com o pedido. No PostgreSQL isso eram duas tabelas e um `JOIN`; no MongoDB é um documento só.
- **Modelo flexível.** Não há schema fixo no banco: a estrutura é definida pelas classes da aplicação.
- **Integração com o Spring.** O Spring Data MongoDB tem a mesma ideia do Spring Data JPA (repositórios, métodos derivados), o que reduziu o retrabalho no backend.
- **Agregações.** O dashboard faz somas, contagens e rankings. O *Aggregation Framework* do MongoDB executa esses cálculos no próprio banco.
- **Outras opções descartadas:**
  - Cassandra e DynamoDB: modelagem guiada por consultas fixas, fracos em filtros dinâmicos;
  - Redis: chave-valor, mais adequado para cache;
  - Neo4j: grafos, sem vantagem para este domínio.

> *"Escolhemos o MongoDB porque o nosso domínio já é naturalmente de documentos. Um pedido com os seus itens é uma unidade: sempre criamos, lemos e excluímos tudo junto. No PostgreSQL isso exigia duas tabelas e junções; no MongoDB vira um único documento. Além disso, o Spring tem um suporte muito parecido com o que já usávamos, e o MongoDB tem um framework de agregação que encaixa bem no nosso dashboard."*

## 2. Modelagem: de tabelas para documentos (2:15 – 3:30)

**Mostrar:** seção 3 do `DIFERENCAS_POSTGRES_MONGODB.md` (6 tabelas → 4 coleções) e, no Compass, um documento da coleção `pedidos` aberto, com o array `itens`.

**Falar:**
- **De 6 tabelas para 4 coleções:** `usuarios`, `clientes`, `produtos` e `pedidos`. As tabelas `endereco` e `produto_pedido` deixaram de existir.
- **Embutir:** o endereço fica dentro do cliente, e os itens ficam dentro do pedido. São dados que só fazem sentido junto do "dono".
- **Referenciar:** o pedido guarda o `clienteId`, e cada item guarda o `produtoId`. Cliente e produto têm vida própria e são editados separadamente.
- **Cópia do nome do produto no item:** preserva o histórico da venda, mesmo que o produto seja renomeado depois.
- **Identificadores:** os ids deixaram de ser números sequenciais (1, 2, 3) e passaram a ser `ObjectId`, o identificador padrão do MongoDB.

> *"Aqui está um pedido no MongoDB. Antes ele ficava espalhado em duas tabelas; agora tudo está num documento: a data, o total, a referência para o cliente e a lista de itens. A regra que seguimos foi: o que pertence ao pedido fica dentro dele; o que tem vida própria, como cliente e produto, fica em outra coleção e é referenciado pelo id."*

## 3. Principais alterações no código (3:30 – 8:30)

### 3.1 Configuração (3:30 – 4:15)

**Mostrar:** `pom.xml`, `application.yaml`, `MongoConfig.java`.

**Falar:**
- **Dependência:** `spring-boot-starter-data-jpa` + driver do PostgreSQL deram lugar ao `spring-boot-starter-data-mongodb`.
- **Conexão:** o `datasource` virou a URI do MongoDB, com `auto-index-creation` para criar os índices a partir das anotações.
- **`MongoConfig`:**
  - habilita transações (`MongoTransactionManager`);
  - grava valores monetários como `Decimal128`. **Destaque:** sem isso, o Spring grava o `BigDecimal` como texto, e as somas do dashboard não funcionariam. Descobrimos isso testando;
  - grava as datas em UTC.

### 3.2 Entidades (4:15 – 5:00)

**Mostrar:** `Pedido.java` e `ItemPedido.java`.

**Falar:**
- **Anotações:** `@Entity`/`@Table` viraram `@Document(collection = "pedidos")`.
- **Referências:** o `@ManyToOne Cliente cliente` virou `String clienteId`, gravado como `ObjectId`.
- **Itens embutidos:** a entidade `ProdutoPedido`, que tinha tabela própria, virou a classe simples `ItemPedido`, guardada numa lista dentro do pedido.
- **Índices:** são declarados na própria classe com `@CompoundIndex`, de acordo com as consultas mais usadas (por exemplo, usuário + data).

### 3.3 Repositórios (5:00 – 5:45)

**Mostrar:** `PedidoRepository.java` e `PedidoCriteria.java`.

**Falar:**
- **Repositórios:** `JpaRepository` virou `MongoRepository`. Os métodos derivados continuam iguais (`findAllByUsuarioId`, `existsByClienteId`...).
- **Exclusões em massa:** deixaram de precisar de `@Query` e `@Modifying`.
- **Consulta nos itens:** o novo `existsByItensProdutoId` procura um produto dentro do array de itens dos pedidos.
- **Filtros dinâmicos:** a `PedidoSpecification`, que usava a Criteria API do JPA, foi substituída pela `PedidoCriteria`, com a `Criteria` do MongoDB.
- **Removidos:** `EnderecoRepository` e `ProdutoPedidoRepository`, porque esses dados agora ficam embutidos.

### 3.4 Services: regras que o banco fazia agora são da aplicação (5:45 – 6:45)

**Mostrar:** `PedidoService.salvar` e `UsuarioService.excluirConta`.

**Falar:**
- **Criar pedido:**
  - antes: salvar o pedido, salvar cada item e salvar o pedido de novo com o total;
  - agora: o documento é montado em memória e gravado **uma vez**. Como é um documento só, a gravação é atômica sem precisar de transação.
- **Integridade referencial:** o MongoDB não tem chave estrangeira. As regras "não excluir cliente ou produto que está em pedido" ficam no service.
- **Exclusão de conta:** é a única operação que mexe em várias coleções, então ela faz a exclusão em cascata manualmente, dentro de uma transação. Isso exige o MongoDB rodando como *replica set*, que configuramos no Docker.

> *"Uma das maiores mudanças é de responsabilidade: no PostgreSQL, a chave estrangeira impedia excluir um cliente que tinha pedidos. No MongoDB não existe isso, então essa verificação passou a ser feita no código."*

### 3.5 Dashboard com agregações (6:45 – 7:45)

**Mostrar:** `DashboardRepository.java`, no método do top produtos. Opcional: o mesmo pipeline rodando na aba *Aggregations* do Compass.

**Falar:**
- **Antes:** o dashboard carregava todos os pedidos do período e calculava tudo em Java. Para o top produtos, fazia uma consulta de itens **para cada pedido** (o problema N+1).
- **Agora:** cada card é uma agregação executada no banco, e o banco devolve só o resultado:
  - `$match` filtra por usuário e período, usando índice;
  - `$unwind` transforma cada item em um documento;
  - `$group` soma as quantidades por produto;
  - `$sort` e `$limit` pegam os 3 primeiros;
  - `$lookup` busca o nome do produto, que é o equivalente ao `JOIN`.
- **Validação:** comparamos os resultados com a versão antiga sobre os mesmos dados, e os valores são idênticos.

### 3.6 API e frontend (7:45 – 8:30)

**Mostrar:** seção 5 do `DIFERENCAS_POSTGRES_MONGODB.md` (JSON antes/depois) e `pedido.model.ts`.

**Falar:**
- **API:** as URLs e os campos continuam os mesmos. A única mudança de contrato é o tipo do id: `"id": 1` virou `"id": "6b10b259..."`.
- **Frontend:**
  - os tipos passaram de `number` para `string`;
  - as páginas deixaram de converter o id da URL com `Number(...)`, o que geraria `NaN`;
  - como o `ObjectId` é longo, a tela mostra um código curto do pedido (`#2AD578`).

## 4. Subindo o banco: Docker e dump (8:30 – 9:15)

**Mostrar:** `docker-compose.yml`, o README (seção "Banco de dados") e o terminal com `docker compose up -d`.

**Falar:**
- **Opção A, Docker:** um comando sobe o MongoDB já como replica set e, na primeira vez, carrega sozinho os dados da apresentação.
- **Opção B, dump:** o arquivo `dump/gestao_pedidos.archive`, importado com `mongorestore`. É o equivalente ao dump SQL que usávamos na Fase 1.
- **Conversão dos dados:** os dados da Fase 1 foram convertidos para documentos por um script (`dump/seed_gestao_pedidos.js`). Os ids viraram `ObjectId`, e o endereço e os itens foram embutidos.

## 5. Demonstração (9:15 – 11:30)

**Mostrar:** a aplicação no navegador, com o Compass ao lado.

**Passo a passo:**

1. **Login** com `teste@gmail.com` / `Teste123`.
2. **Dashboard**, filtrando de 01/06/2026 a 30/09/2026:
   - faturamento **R$ 3.430,00**, **5** pedidos, **4** clientes;
   - top produtos: ESTOJO NECESSAIRE TAM P e PESOS DE PORTA SAQUINHO GR;
   - os mesmos números da Fase 1.
3. **Pedidos:**
   - abrir um pedido e mostrar a URL com o `ObjectId`;
   - criar um pedido novo com 2 itens e conferir o total.
4. **Compass:** atualizar a coleção `pedidos` e mostrar **o documento que acabou de ser criado**, com os itens dentro dele.
5. **Editar** o pedido (mudar a quantidade de um item) e mostrar o total recalculado.
6. **Regra de integridade:** tentar excluir um produto que está em um pedido e mostrar a mensagem "Produto vinculado a um pedido não pode ser deletado".
7. **Excluir** o pedido criado e mostrar que ele some da lista e do dashboard.

> *"Como dá para ver, para o usuário nada mudou: as mesmas telas, os mesmos números e as mesmas regras. O que mudou foi por baixo: cada pedido agora é um documento, e o dashboard é calculado direto no banco."*

## Conclusão (11:30 – 12:00)

**Mostrar:** seção 8 do `DIFERENCAS_POSTGRES_MONGODB.md` (vantagens e cuidados).

**Falar:**
- **Ganhos:**
  - menos consultas e nenhum `JOIN` para ler um pedido;
  - gravação atômica por documento;
  - dashboard calculado no banco;
  - ambiente reproduzível com Docker.
- **Cuidados:**
  - a integridade passou a ser responsabilidade da aplicação;
  - transações exigem replica set;
  - o nome do produto é copiado nos itens (desnormalização).
- **Fechamento:** a migração manteve o comportamento da aplicação e aproveitou o que o modelo de documentos tem de melhor.

## Dicas para a gravação

- **Tempo:** se passar de 12 minutos, encurte os blocos 3.3 (repositórios) e 3.6 (API e frontend). Mantenha o 3.5 (dashboard) e a demonstração, que são os pontos mais fortes.
- **Momento de destaque:** criar o pedido na tela e mostrar o documento dele no Compass é o que deixa mais claro o que mudou.
- **Erro em sequência:** se algo der errado durante a demonstração, volte aos dados base com `docker compose down -v` e `docker compose up -d`, faça login de novo e regrave só a parte final.
