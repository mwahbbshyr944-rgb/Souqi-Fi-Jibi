import express, { Request, Response, NextFunction } from "express";
import { AuthRequest } from "./middleware/requireAdmin";
import { paymentsRouter } from "./routes/payments.routes";
import { adminPaymentsRouter } from "./routes/adminPayments.routes";

export const app = express();

app.use(express.json({ limit: "2mb" }));

// فحص جاهزية الخدمة
app.get("/health", (_req: Request, res: Response) => {
  res.status(200).json({ ok: true, service: "souqi-fi-jeebi-api" });
});

// وسيط تحقق مبدئي من هوية المستخدم (يُستبدل لاحقاً بتحقق JWT الحقيقي)
function attachUserFromHeaders(req: AuthRequest, res: Response, next: NextFunction) {
  const userIdHeader = req.header("x-user-id");
  const roleHeader = req.header("x-user-role") as
    | "user"
    | "store"
    | "moderator"
    | "admin"
    | undefined;

  if (!userIdHeader) {
    return res.status(401).json({ error: "MISSING_USER_ID" });
  }

  const id = Number(userIdHeader);
  if (!Number.isInteger(id) || id <= 0) {
    return res.status(400).json({ error: "INVALID_USER_ID" });
  }

  req.user = {
    id,
    role: roleHeader && ["user", "store", "moderator", "admin"].includes(roleHeader)
      ? roleHeader
      : "user",
  };

  return next();
}

app.use("/api", attachUserFromHeaders);
app.use("/api/payments", paymentsRouter);
app.use("/api/admin", adminPaymentsRouter);

const port = Number(process.env.PORT || 3000);
if (process.env.START_SERVER !== "false") {
  app.listen(port, () => {
    console.log(`Souqi Fi Jeebi API running on port ${port}`);
  });
}
