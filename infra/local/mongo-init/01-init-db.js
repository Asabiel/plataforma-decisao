const targetDbName = process.env.MONGO_INITDB_DATABASE || "appdb";
const appDb = db.getSiblingDB(targetDbName);

if (!appDb.getCollectionNames().includes("_vault_bootstrap")) {
  appDb.createCollection("_vault_bootstrap");
}

appDb._vault_bootstrap.updateOne(
  { _id: "init" },
  {
    $set: {
      initializedAt: new Date(),
      description: "Banco local inicializado pelo docker-compose do Cofre de Contexto"
    }
  },
  { upsert: true }
);
