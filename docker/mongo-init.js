const applicationDatabase = db.getSiblingDB("motoshop");

applicationDatabase.createUser({
  user: "motoshop",
  pwd: process.env.MONGO_APP_PASSWORD,
  roles: [{ role: "readWrite", db: "motoshop" }],
});
