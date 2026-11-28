// Server-side off-device autonomous research job for NOVA EARNING AI.
// Uses only public HTTPS APIs and optional encrypted GitHub Actions secrets (never hardcoded keys).

import fs from "node:fs";

const targetRegion = process.env.TARGET_REGION || "Pakistan";
const webhookUrl = (process.env.NOVA_BACKEND_WEBHOOK_URL || "").trim();

async function fetchJson(url) {
  const res = await fetch(url, {
    headers: { "User-Agent": "NovaEarningAI-ServerScheduler/1.0" },
  });
  if (!res.ok) throw new Error(`HTTP ${res.status} for ${url}`);
  return res.json();
}

async function run() {
  const findings = [];
  const errors = [];

  try {
    const remotive = await fetchJson("https://remotive.com/api/remote-jobs?limit=10");
    for (const job of remotive.jobs || []) {
      findings.push({
        source: "Remotive",
        title: `${job.company_name} - ${job.title}`,
        url: job.url,
        region: job.candidate_required_location || "Worldwide",
      });
    }
  } catch (err) {
    errors.push(`Remotive: ${err.message}`);
  }

  try {
    const hf = await fetchJson("https://huggingface.co/api/datasets?search=rlhf+evaluation&limit=6");
    for (const ds of hf || []) {
      findings.push({
        source: "HuggingFace",
        title: ds.id,
        url: `https://huggingface.co/datasets/${ds.id}`,
        region: "Global",
      });
    }
  } catch (err) {
    errors.push(`HuggingFace: ${err.message}`);
  }

  const report = {
    generatedAtIso: new Date().toISOString(),
    targetRegion,
    totalFindings: findings.length,
    errors,
    findings,
  };

  fs.writeFileSync("nova-daily-research-report.json", JSON.stringify(report, null, 2));
  console.log(`Generated daily report with ${findings.length} findings and ${errors.length} error(s).`);

  if (webhookUrl.startsWith("https://")) {
    const resp = await fetch(webhookUrl, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(report),
    });
    console.log(`Webhook sync HTTP ${resp.status}`);
  }
}

run().catch((err) => {
  console.error(err);
  process.exit(1);
});
