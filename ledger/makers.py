"""Who made it, and where: one name per maker, and the state from the printed address."""
import re

from ledger.clean import maker, tidy

# Full names and towns first; two-letter forms only after a comma, bracket or dash.
STATES = {
    "Himachal Pradesh": (r"himachal|solan|baddi|sirmou?r|kala.?amb|nalagarh|paonta|barotiwala|una\b|kangra", r"H\.? ?P"),
    "Uttarakhand": (r"uttara?k?hand|uttaranchal|ha?ridwar|roorkee|dehradun|selaqui|sidcul|bhagwanpur|kashipur|rudrapur|pantnagar", r"U\.? ?K"),
    "Gujarat": (r"gujarat|ahmedabad|ahemdabad|vadodara|gandhinagar|ankleshwar|vapi\b|surat\b|rajkot|mehsana|bhavnagar", r"Guj\.?"),
    "Maharashtra": (r"maharashtra|mumbai|\bthane|\bpune\b|palghar|nashik|nasik|aurangabad|nagpur|tarapur|kolhapur|solapur", r"M\.? ?S"),
    "Madhya Pradesh": (r"madhya|indore|pithampur|ujjain|bhopal|dewas|ratlam|gwalior", r"M\.? ?P"),
    "Punjab": (r"punjab|mohali|dera.?bassi|ludhiana|amritsar|jalandhar|zirakpur", r"Pb\.?"),
    "Haryana": (r"haryana|karnal|ambala|bahadurgarh|panchkula|faridabad|sonipat|gurgaon|gurugram|barwala|yamuna.?nagar", r"H\.? ?R"),
    "Tamil Nadu": (r"tamil.?nadu|chennai|kanch[ei]+puram|hosur|madurai|coimbatore|thiruvallur|tiruvallur|villupuram", r"T\.? ?N"),
    "Telangana": (r"telangana|hyderabad|secunderabad|medak|medchal|ranga.?reddy|sangareddy", r"T\.? ?S"),
    "Andhra Pradesh": (r"andhra|visakhapatnam|vijayawada|guntur|nellore|krishna dist", r"A\.? ?P"),
    "Karnataka": (r"karnataka|bangalore|bengaluru|mysore|mysuru|hubli|tumkur|bidar", r"K\.? ?A"),
    "Puducherry": (r"pondicherry|puducherry", r"P\.? ?Y"),
    "Rajasthan": (r"rajasthan|jaipur|alwar|bhiwadi|jodhpur|udaipur|\bkota\b|ajmer", r"Raj\.?"),
    "Uttar Pradesh": (r"uttar.?pradesh|ghaziabad|lucknow|meerut|kanpur|noida|agra\b|aligarh|varanasi|muzaffarnagar|mathura", r"U\.? ?P"),
    "West Bengal": (r"west.?bengal|kolkata|howrah|hooghly|parganas|siliguri", r"W\.? ?B"),
    "Kerala": (r"kerala|kochi|ernakulam|alappuzha|thrissur|palakkad", r"K\.? ?L"),
    "Assam": (r"assam|guwahati|kamrup", r"$^"),
    "Bihar": (r"bihar|patna|hajipur|muzaffarpur", r"$^"),
    "Sikkim": (r"sikkim|gangtok|rangpo|namchi|namthang", r"$^"),
    "Goa": (r"\bgoa\b|verna\b|ponda\b", r"$^"),
    "Jammu and Kashmir": (r"jammu|kashmir|samba\b|kathua", r"J ?& ?K"),
    "Daman, Diu and Dadra": (r"\bdaman\b|dadra|silvassa", r"$^"),
    "Delhi": (r"\bdelhi\b", r"$^"), "Odisha": (r"odisha|orissa|cuttack|bhubaneswar", r"$^"),
    "Chhattisgarh": (r"chh?att?isgarh|raipur|durg\b", r"C\.? ?G"), "Jharkhand": (r"jharkhand|ranchi|jamshedpur", r"$^"),
}
# First digits of the postal code, longest match first. Used only when no state or town is named.
PIN = {"605": "Puducherry", "403": "Goa", "737": "Sikkim", "396": "", "160": "", "248": "Uttarakhand", "249": "Uttarakhand", "263": "Uttarakhand", "246": "Uttarakhand", "247": "",
       "244": "", "11": "Delhi", "12": "Haryana", "13": "Haryana", "14": "Punjab", "15": "Punjab", "17": "Himachal Pradesh", "20": "Uttar Pradesh", "21": "Uttar Pradesh",
       "22": "Uttar Pradesh", "23": "Uttar Pradesh", "24": "Uttar Pradesh", "25": "Uttar Pradesh", "26": "Uttar Pradesh", "27": "Uttar Pradesh", "28": "Uttar Pradesh",
       "30": "Rajasthan", "31": "Rajasthan", "32": "Rajasthan", "33": "Rajasthan", "34": "Rajasthan", "36": "Gujarat", "37": "Gujarat", "38": "Gujarat", "39": "Gujarat",
       "40": "Maharashtra", "41": "Maharashtra", "42": "Maharashtra", "43": "Maharashtra", "44": "Maharashtra", "45": "Madhya Pradesh", "46": "Madhya Pradesh", "47": "Madhya Pradesh",
       "48": "Madhya Pradesh", "49": "Chhattisgarh", "50": "Telangana", "51": "Andhra Pradesh", "52": "Andhra Pradesh", "53": "Andhra Pradesh", "56": "Karnataka", "57": "Karnataka",
       "58": "Karnataka", "59": "Karnataka", "60": "Tamil Nadu", "61": "Tamil Nadu", "62": "Tamil Nadu", "63": "Tamil Nadu", "64": "Tamil Nadu", "67": "Kerala", "68": "Kerala",
       "69": "Kerala", "70": "West Bengal", "71": "West Bengal", "72": "West Bengal", "73": "West Bengal", "74": "West Bengal", "75": "Odisha", "76": "Odisha", "77": "Odisha",
       "78": "Assam", "80": "Bihar", "84": "Bihar", "85": "Bihar", "81": "", "82": "", "83": "Jharkhand"}
ABROAD = re.compile(r"\b(china|nepal|bangladesh|usa|u\.s\.a|germany|italy|korea|japan|thailand|vietnam|switzerland|france|ireland|spain|pakistan)\b", re.I)
SAME = {"m s": "", "pharmaceutical": "pharma", "pharmaceuticals": "pharma", "pharmaceutials": "pharma", "pharmaceuticls": "pharma", "pharmaceutcals": "pharma",
        "laboratories": "labs", "laboratory": "labs", "lab": "labs", "lifesciences": "life sciences", "lifescience": "life sciences", "science": "sciences",
        "healthcare": "health care", "biotechnology": "biotech", "limited": "", "ltd": "", "pvt": "", "private": "", "p": "", "the": "", "co": "", "company": "", "india": "", "i": ""}


def state(address):
    """The last state named wins: 'Delhi Rohtak Road, ... Haryana' is in Haryana."""
    a = tidy(address)
    hits = []
    for name, (words, short) in STATES.items():
        hits += [(m.start() + (0 if name != "Delhi" else -200), name) for m in re.finditer(words, a, re.I)]
        hits += [(m.start(), name) for m in re.finditer(rf"[,(\-\s.]\s*({short})\s*\.?\s*([)\-,.]|\d{{6}}|India|$)", a)]
    if hits:
        return max(hits)[1]
    if ABROAD.search(a):
        return "Outside India"
    codes = re.findall(r"(?<!\d)([1-8]\d{2})\s?(\d{3})(?!\d)", a)
    return PIN.get(codes[-1][0], PIN.get(codes[-1][0][:2], "")) if codes else ""


def key(address):
    """Same maker, same key: spelling of 'Pvt Ltd', 'Pharmaceuticals' and spaces does not matter."""
    words = re.sub(r"[^a-z ]", " ", maker(address).lower()).split()
    return "".join(SAME.get(w, w) for w in words).replace(" ", "")


def unknown(address):
    return not key(address) or bool(re.match(r"(under ?investigation|not ?(mentioned|applicable|available|known)|na$|nil$|spurious)", key(address)))
