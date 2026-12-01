// Server-side off-device autonomous research job for NOVA EARNING AI.
// Uses only public HTTPS APIs and optional encrypted GitHub Actions secrets (never hardcoded keys).

import fs from "node:fs";

const targetRegion = process.env.TARGET_REGION || "Pakistan";
const webhookUrl = (process.env.NOVA_BACKEND_WEBHOOK_URL || "").trim();
const telegramHandles = (process.env.NOVA_TELEGRAM_CHANNELS || "remoteworkjobs,freedatalabeling")
  .split(",")
  .map((s) => s.trim().replace(/^@/, ""))
  .filter((s) => /^[a-zA-Z0-9_]{4,64}$/.test(s));

const SCAM_KEYWORDS = [
  "guaranteed profit",
  "vip deposit",
  "pay to unlock",
  "deposit to withdraw",
  "activation fee",
  "mod apk",
  "ponzi",
];

function classifyFinding(title, url, text) {
  const lower = `${title} ${url} ${text}`.toLowerCase();
  const hasHttps = typeof url === "string" && url.startsWith("https://");
  const scamHit = SCAM_KEYWORDS.find((k) => lower.includes(k));
  if (!hasHttps || scamHit || lower.endsWith(".apk")) {
    return { status: "HIGH RISK", reason: scamHit || "Non-HTTPS or APK link" };
  }
  return { status: "NEW — NEEDS REVIEW", reason: "" };
}

async function fetchJson(url) {
  const res = await fetch(url, {
    headers: { "User-Agent": "NovaEarningAI-ServerScheduler/2.0" },
  });
  if (!res.ok) throw new Error(`HTTP ${res.status} for ${url}`);
  return res.json();
}

async function fetchText(url) {
  const res = await fetch(url, {
    headers: { "User-Agent": "Mozilla/5.0 Chrome/131.0.0.0" },
  });
  if (!res.ok) throw new Error(`HTTP ${res.status} for ${url}`);
  return res.text();
}

async function run() {
  const findings = [];
  const telegramPosts = [];
  const errors = [];

  try {
    const remoteOk = await fetchJson("https://remoteok.com/api");
    for (const item of Array.isArray(remoteOk) ? remoteOk.slice(1, 10) : []) {
      if (item.position && item.url) {
        const title = `${item.company || "Remote"} - ${item.position}`;
        const check = classifyFinding(title, item.url, (item.tags || []).join(" "));
        findings.push({
          source: "RemoteOK",
          title,
          url: item.url,
          region: item.location || "Worldwide",
          verificationStatus: check.status,
          rejectionReason: check.reason,
        });
      }
    }
  } catch (err) {
    errors.push(`RemoteOK: ${err.message}`);
  }

  try {
    const remotive = await fetchJson("https://remotive.com/api/remote-jobs?limit=10");
    for (const job of remotive.jobs || []) {
      const title = `${job.company_name} - ${job.title}`;
      const check = classifyFinding(title, job.url, job.category || "");
      findings.push({
        source: "Remotive",
        title,
        url: job.url,
        region: job.candidate_required_location || "Worldwide",
        verificationStatus: check.status,
        rejectionReason: check.reason,
      });
    }
  } catch (err) {
    errors.push(`Remotive: ${err.message}`);
  }

  try {
    const arbeitnow = await fetchJson("https://www.arbeitnow.com/api/job-board-api");
    for (const job of (arbeitnow.data || []).filter((j) => j.remote).slice(0, 6)) {
      const title = `${job.company_name} - ${job.title}`;
      const check = classifyFinding(title, job.url, "");
      findings.push({
        source: "Arbeitnow",
        title,
        url: job.url,
        region: job.location || "Remote",
        verificationStatus: check.status,
        rejectionReason: check.reason,
      });
    }
  } catch (err) {
    errors.push(`Arbeitnow: ${err.message}`);
  }

  try {
    const jobicy = await fetchJson("https://jobicy.com/api/v2/remote-jobs?count=8");
    for (const job of jobicy.jobs || []) {
      const title = `${job.companyName} - ${job.jobTitle}`;
      const check = classifyFinding(title, job.url, job.jobExcerpt || "");
      findings.push({
        source: "Jobicy",
        title,
        url: job.url,
        region: job.jobGeo || "Worldwide",
        verificationStatus: check.status,
        rejectionReason: check.reason,
      });
    }
  } catch (err) {
    errors.push(`Jobicy: ${err.message}`);
  }

  try {
    const hn = await fetchJson("https://hn.algolia.com/api/v1/search?query=AI%20evaluation%20freelance&tags=story&hitsPerPage=6");
    for (const hit of hn.hits || []) {
      if (hit.url) {
        const check = classifyFinding(hit.title || "", hit.url, "");
        findings.push({
          source: "HackerNews",
          title: hit.title,
          url: hit.url,
          region: "Global",
          verificationStatus: check.status,
          rejectionReason: check.reason,
        });
      }
    }
  } catch (err) {
    errors.push(`HackerNews: ${err.message}`);
  }

  try {
    const hf = await fetchJson("https://huggingface.co/api/datasets?search=rlhf+evaluation&limit=6");
    for (const ds of hf || []) {
      const url = `https://huggingface.co/datasets/${ds.id}`;
      findings.push({
        source: "HuggingFace",
        title: ds.id,
        url,
        region: "Global",
        verificationStatus: "NEW — NEEDS REVIEW",
        rejectionReason: "",
      });
    }
  } catch (err) {
    errors.push(`HuggingFace: ${err.message}`);
  }

  for (const handle of telegramHandles) {
    try {
      const html = await fetchText(`https://t.me/s/${handle}`);
      const matches = [...html.matchAll(/data-post="([^"]+)"[\s\S]*?tgme_widget_message_text[^>]*>([\s\S]*?)<\/div>/g)].slice(-4);
      for (const m of matches) {
        const text = m[2].replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim();
        const urlMatch = text.match(/https:\/\/[^\s]+/);
        telegramPosts.push({
          handle,
          postUrl: `https://t.me/${m[1]}`,
          excerpt: text.slice(0, 240),
          extractedUrl: urlMatch ? urlMatch[0] : "",
        });
      }
    } catch (err) {
      errors.push(`Telegram @${handle}: ${err.message}`);
    }
  }

  const report = {
    generatedAtIso: new Date().toISOString(),
    targetRegion,
    totalFindings: findings.length,
    telegramPostsProcessed: telegramPosts.length,
    highRiskFiltered: findings.filter((f) => f.verificationStatus === "HIGH RISK").length,
    errors,
    findings,
    telegramPosts,
  };

  fs.writeFileSync("nova-daily-research-report.json", JSON.stringify(report, null, 2));
  console.log(`Generated daily report: ${findings.length} findings, ${telegramPosts.length} Telegram posts, ${errors.length} error(s).`);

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
