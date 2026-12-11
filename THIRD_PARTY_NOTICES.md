# AvoCARDo — preliminary third-party notices

This review inventory records 36 distinct resolved runtime coordinate/artifact pairs, available licence texts and 150 detected copyright-header entries from exact-version source review. It is not a certification of completeness: component-specific and multiline copyright/NOTICE obligations and final distributed APK contents require sign-off before public distribution.

- Eclipse Paho Java MQTT client — Eclipse Foundation and contributors. Version 1.2.5. [Exact release dual licensing](https://github.com/eclipse-paho/paho.mqtt.java/blob/v1.2.5/LICENSE) (EPL-2.0 / EDL-1.0). Both EDL-1.0 and EPL-2.0 texts reproduced below; remaining Paho component copyright and notice review pending.
- JourneyApps ZXing Android Embedded 4.3.0 — Apache-2.0 (full text in the accompanying [LICENSE](LICENSE)). Upstream README attribution, reproduced as written: Copyright (C) 2012-201 ZXing authors, Journey Mobile. See the [versioned COPYING file](https://github.com/journeyapps/zxing-android-embedded/blob/v4.3.0/COPYING) and [README licence section](https://github.com/journeyapps/zxing-android-embedded/blob/v4.3.0/README.md#license). The truncated year is present upstream; additional source-level copyright and NOTICE checks remain pending.
- ZXing core 3.4.1 — Copyright (C) ZXing authors; Apache-2.0 (full text in the accompanying [LICENSE](LICENSE)). See the [exact release licence](https://github.com/zxing/zxing/blob/zxing-3.4.1/LICENSE) and [core module POM](https://github.com/zxing/zxing/blob/zxing-3.4.1/core/pom.xml). The POM declares only a test-scope JUnit dependency; the resolved Android runtime inventory does not include jai-imageio. Upstream's repository-wide jai-imageio notice is not treated as an Android runtime dependency. Check remaining component-specific notices before release.
- AndroidX — all 25 resolved modules declare Apache-2.0 directly in their exact-version Maven POMs (private evidence run 48010809650). Full licence in the accompanying [LICENSE](LICENSE). See version-specific inventory below. Copyright and any additional notice obligations remain under review.
- Kotlin, Kotlin Coroutines and JetBrains Annotations — all seven resolved artifacts declare Apache-2.0 directly in their exact-version Maven POMs (private evidence run 48010809650). Full licence in the accompanying [LICENSE](LICENSE). See version-specific inventory below. Source-level copyright and other required notices remain under review.

- Google Guava ListenableFuture 1.0 — Apache-2.0, declared by the parent Maven POM (private evidence run 48010809650). Full licence in the accompanying [LICENSE](LICENSE). [Exact artifact POM](https://repo.maven.apache.org/maven2/com/google/guava/listenablefuture/1.0/listenablefuture-1.0.pom). The runtime inventory includes only ListenableFuture, not the full Guava library. The source archive was retrieved successfully; one copyright header was detected and requires review.

## Optional data providers

This product uses the TMDB API but is not endorsed or certified by TMDB.

The bundled TMDB Alt short (blue) mark remains TMDB property, not licensed as original AvoCARDo software. See [official attribution requirements](https://developer.themoviedb.org/docs/faq) and [asset provenance](docs/licensing-review.md).

TVmaze API data: [TVmaze](https://www.tvmaze.com/api), [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); preserve record attribution and applicable ShareAlike obligations. Artwork rights remain separate.

YouTube content: [YouTube](https://www.youtube.com/). External API enrichment and direct thumbnail requests remain disabled in the Android and Player release candidate. The staged Google-hosted wordmark is a third-party asset for a disabled prototype; no rights are granted under Apache-2.0. See [YouTube API policies](https://developers.google.com/youtube/terms/developer-policies) and [branding guidance](https://developers.google.com/youtube/terms/branding-guidelines).

Optional channel/logo catalogue: [iptv-org](https://github.com/iptv-org/api). Third-party images and trademarks retain their respective rights.

All third-party names are used descriptively. AvoCARDo is independent and is not endorsed by these services. The original AvoCARDo software uses [Apache-2.0](LICENSE); these third-party rights and obligations are separate.

See the [licensing review](docs/licensing-review.md) for remaining tasks.

## Eclipse Paho MQTT Java 1.2.5 — EDL-1.0

Source: https://github.com/eclipse-paho/paho.mqtt.java/blob/v1.2.5/edl-v10

Eclipse Distribution License - v 1.0

Copyright (c) 2007, Eclipse Foundation, Inc. and its licensors.

All rights reserved.

Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following conditions are met:

    Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.
    Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following disclaimer in the documentation and/or other materials provided with the distribution.
    Neither the name of the Eclipse Foundation, Inc. nor the names of its contributors may be used to endorse or promote products derived from this software without specific prior written permission. 

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

## Eclipse Paho MQTT Java 1.2.5 — EPL-2.0

Source: https://github.com/eclipse-paho/paho.mqtt.java/blob/v1.2.5/epl-v20

Eclipse Public License - v 2.0

    THE ACCOMPANYING PROGRAM IS PROVIDED UNDER THE TERMS OF THIS ECLIPSE
    PUBLIC LICENSE ("AGREEMENT"). ANY USE, REPRODUCTION OR DISTRIBUTION
    OF THE PROGRAM CONSTITUTES RECIPIENT'S ACCEPTANCE OF THIS AGREEMENT.

1. DEFINITIONS

"Contribution" means:

  a) in the case of the initial Contributor, the initial content
     Distributed under this Agreement, and

  b) in the case of each subsequent Contributor:
     i) changes to the Program, and
     ii) additions to the Program;
  where such changes and/or additions to the Program originate from
  and are Distributed by that particular Contributor. A Contribution
  "originates" from a Contributor if it was added to the Program by
  such Contributor itself or anyone acting on such Contributor's behalf.
  Contributions do not include changes or additions to the Program that
  are not Modified Works.

"Contributor" means any person or entity that Distributes the Program.

"Licensed Patents" mean patent claims licensable by a Contributor which
are necessarily infringed by the use or sale of its Contribution alone
or when combined with the Program.

"Program" means the Contributions Distributed in accordance with this
Agreement.

"Recipient" means anyone who receives the Program under this Agreement
or any Secondary License (as applicable), including Contributors.

"Derivative Works" shall mean any work, whether in Source Code or other
form, that is based on (or derived from) the Program and for which the
editorial revisions, annotations, elaborations, or other modifications
represent, as a whole, an original work of authorship.

"Modified Works" shall mean any work in Source Code or other form that
results from an addition to, deletion from, or modification of the
contents of the Program, including, for purposes of clarity any new file
in Source Code form that contains any contents of the Program. Modified
Works shall not include works that contain only declarations,
interfaces, types, classes, structures, or files of the Program solely
in each case in order to link to, bind by name, or subclass the Program
or Modified Works thereof.

"Distribute" means the acts of a) distributing or b) making available
in any manner that enables the transfer of a copy.

"Source Code" means the form of a Program preferred for making
modifications, including but not limited to software source code,
documentation source, and configuration files.

"Secondary License" means either the GNU General Public License,
Version 2.0, or any later versions of that license, including any
exceptions or additional permissions as identified by the initial
Contributor.

2. GRANT OF RIGHTS

  a) Subject to the terms of this Agreement, each Contributor hereby
  grants Recipient a non-exclusive, worldwide, royalty-free copyright
  license to reproduce, prepare Derivative Works of, publicly display,
  publicly perform, Distribute and sublicense the Contribution of such
  Contributor, if any, and such Derivative Works.

  b) Subject to the terms of this Agreement, each Contributor hereby
  grants Recipient a non-exclusive, worldwide, royalty-free patent
  license under Licensed Patents to make, use, sell, offer to sell,
  import and otherwise transfer the Contribution of such Contributor,
  if any, in Source Code or other form. This patent license shall
  apply to the combination of the Contribution and the Program if, at
  the time the Contribution is added by the Contributor, such addition
  of the Contribution causes such combination to be covered by the
  Licensed Patents. The patent license shall not apply to any other
  combinations which include the Contribution. No hardware per se is
  licensed hereunder.

  c) Recipient understands that although each Contributor grants the
  licenses to its Contributions set forth herein, no assurances are
  provided by any Contributor that the Program does not infringe the
  patent or other intellectual property rights of any other entity.
  Each Contributor disclaims any liability to Recipient for claims
  brought by any other entity based on infringement of intellectual
  property rights or otherwise. As a condition to exercising the
  rights and licenses granted hereunder, each Recipient hereby
  assumes sole responsibility to secure any other intellectual
  property rights needed, if any. For example, if a third party
  patent license is required to allow Recipient to Distribute the
  Program, it is Recipient's responsibility to acquire that license
  before distributing the Program.

  d) Each Contributor represents that to its knowledge it has
  sufficient copyright rights in its Contribution, if any, to grant
  the copyright license set forth in this Agreement.

  e) Notwithstanding the terms of any Secondary License, no
  Contributor makes additional grants to any Recipient (other than
  those set forth in this Agreement) as a result of such Recipient's
  receipt of the Program under the terms of a Secondary License
  (if permitted under the terms of Section 3).

3. REQUIREMENTS

3.1 If a Contributor Distributes the Program in any form, then:

  a) the Program must also be made available as Source Code, in
  accordance with section 3.2, and the Contributor must accompany
  the Program with a statement that the Source Code for the Program
  is available under this Agreement, and informs Recipients how to
  obtain it in a reasonable manner on or through a medium customarily
  used for software exchange; and

  b) the Contributor may Distribute the Program under a license
  different than this Agreement, provided that such license:
     i) effectively disclaims on behalf of all other Contributors all
     warranties and conditions, express and implied, including
     warranties or conditions of title and non-infringement, and
     implied warranties or conditions of merchantability and fitness
     for a particular purpose;

     ii) effectively excludes on behalf of all other Contributors all
     liability for damages, including direct, indirect, special,
     incidental and consequential damages, such as lost profits;

     iii) does not attempt to limit or alter the recipients' rights
     in the Source Code under section 3.2; and

     iv) requires any subsequent distribution of the Program by any
     party to be under a license that satisfies the requirements
     of this section 3.

3.2 When the Program is Distributed as Source Code:

  a) it must be made available under this Agreement, or if the
  Program (i) is combined with other material in a separate file or
  files made available under a Secondary License, and (ii) the initial
  Contributor attached to the Source Code the notice described in
  Exhibit A of this Agreement, then the Program may be made available
  under the terms of such Secondary Licenses, and

  b) a copy of this Agreement must be included with each copy of
  the Program.

3.3 Contributors may not remove or alter any copyright, patent,
trademark, attribution notices, disclaimers of warranty, or limitations
of liability ("notices") contained within the Program from any copy of
the Program which they Distribute, provided that Contributors may add
their own appropriate notices.

4. COMMERCIAL DISTRIBUTION

Commercial distributors of software may accept certain responsibilities
with respect to end users, business partners and the like. While this
license is intended to facilitate the commercial use of the Program,
the Contributor who includes the Program in a commercial product
offering should do so in a manner which does not create potential
liability for other Contributors. Therefore, if a Contributor includes
the Program in a commercial product offering, such Contributor
("Commercial Contributor") hereby agrees to defend and indemnify every
other Contributor ("Indemnified Contributor") against any losses,
damages and costs (collectively "Losses") arising from claims, lawsuits
and other legal actions brought by a third party against the Indemnified
Contributor to the extent caused by the acts or omissions of such
Commercial Contributor in connection with its distribution of the Program
in a commercial product offering. The obligations in this section do not
apply to any claims or Losses relating to any actual or alleged
intellectual property infringement. In order to qualify, an Indemnified
Contributor must: a) promptly notify the Commercial Contributor in
writing of such claim, and b) allow the Commercial Contributor to control,
and cooperate with the Commercial Contributor in, the defense and any
related settlement negotiations. The Indemnified Contributor may
participate in any such claim at its own expense.

For example, a Contributor might include the Program in a commercial
product offering, Product X. That Contributor is then a Commercial
Contributor. If that Commercial Contributor then makes performance
claims, or offers warranties related to Product X, those performance
claims and warranties are such Commercial Contributor's responsibility
alone. Under this section, the Commercial Contributor would have to
defend claims against the other Contributors related to those performance
claims and warranties, and if a court requires any other Contributor to
pay any damages as a result, the Commercial Contributor must pay
those damages.

5. NO WARRANTY

EXCEPT AS EXPRESSLY SET FORTH IN THIS AGREEMENT, AND TO THE EXTENT
PERMITTED BY APPLICABLE LAW, THE PROGRAM IS PROVIDED ON AN "AS IS"
BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, EITHER EXPRESS OR
IMPLIED INCLUDING, WITHOUT LIMITATION, ANY WARRANTIES OR CONDITIONS OF
TITLE, NON-INFRINGEMENT, MERCHANTABILITY OR FITNESS FOR A PARTICULAR
PURPOSE. Each Recipient is solely responsible for determining the
appropriateness of using and distributing the Program and assumes all
risks associated with its exercise of rights under this Agreement,
including but not limited to the risks and costs of program errors,
compliance with applicable laws, damage to or loss of data, programs
or equipment, and unavailability or interruption of operations.

6. DISCLAIMER OF LIABILITY

EXCEPT AS EXPRESSLY SET FORTH IN THIS AGREEMENT, AND TO THE EXTENT
PERMITTED BY APPLICABLE LAW, NEITHER RECIPIENT NOR ANY CONTRIBUTORS
SHALL HAVE ANY LIABILITY FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING WITHOUT LIMITATION LOST
PROFITS), HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
ARISING IN ANY WAY OUT OF THE USE OR DISTRIBUTION OF THE PROGRAM OR THE
EXERCISE OF ANY RIGHTS GRANTED HEREUNDER, EVEN IF ADVISED OF THE
POSSIBILITY OF SUCH DAMAGES.

7. GENERAL

If any provision of this Agreement is invalid or unenforceable under
applicable law, it shall not affect the validity or enforceability of
the remainder of the terms of this Agreement, and without further
action by the parties hereto, such provision shall be reformed to the
minimum extent necessary to make such provision valid and enforceable.

If Recipient institutes patent litigation against any entity
(including a cross-claim or counterclaim in a lawsuit) alleging that the
Program itself (excluding combinations of the Program with other software
or hardware) infringes such Recipient's patent(s), then such Recipient's
rights granted under Section 2(b) shall terminate as of the date such
litigation is filed.

All Recipient's rights under this Agreement shall terminate if it
fails to comply with any of the material terms or conditions of this
Agreement and does not cure such failure in a reasonable period of
time after becoming aware of such noncompliance. If all Recipient's
rights under this Agreement terminate, Recipient agrees to cease use
and distribution of the Program as soon as reasonably practicable.
However, Recipient's obligations under this Agreement and any licenses
granted by Recipient relating to the Program shall continue and survive.

Everyone is permitted to copy and distribute copies of this Agreement,
but in order to avoid inconsistency the Agreement is copyrighted and
may only be modified in the following manner. The Agreement Steward
reserves the right to publish new versions (including revisions) of
this Agreement from time to time. No one other than the Agreement
Steward has the right to modify this Agreement. The Eclipse Foundation
is the initial Agreement Steward. The Eclipse Foundation may assign the
responsibility to serve as the Agreement Steward to a suitable separate
entity. Each new version of the Agreement will be given a distinguishing
version number. The Program (including Contributions) may always be
Distributed subject to the version of the Agreement under which it was
received. In addition, after a new version of the Agreement is published,
Contributor may elect to Distribute the Program (including its
Contributions) under the new version.

Except as expressly stated in Sections 2(a) and 2(b) above, Recipient
receives no rights or licenses to the intellectual property of any
Contributor under this Agreement, whether expressly, by implication,
estoppel or otherwise. All rights in the Program not expressly granted
under this Agreement are reserved. Nothing in this Agreement is intended
to be enforceable by any entity that is not a Contributor or Recipient.
No third-party beneficiary rights are created under this Agreement.

Exhibit A - Form of Secondary Licenses Notice

"This Source Code may also be made available under the following 
Secondary Licenses when the conditions for such availability set forth 
in the Eclipse Public License, v. 2.0 are satisfied: {name license(s),
version(s), and exceptions or additional permissions here}."

  Simply including a copy of this Agreement, including this Exhibit A
  is not sufficient to license the Source Code under Secondary Licenses.

  If it is not possible or desirable to put the notice in a particular
  file, then You may include the notice in a location (such as a LICENSE
  file in a relevant directory) where a recipient would be likely to
  look for such a notice.

  You may add additional accurate notices of copyright ownership.

## ZXing 3.4.1 — upstream licence and notices

Source: https://github.com/zxing/zxing/blob/zxing-3.4.1/LICENSE

Apache License
                           Version 2.0, January 2004
                        http://www.apache.org/licenses/

   TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

   1. Definitions.

      "License" shall mean the terms and conditions for use, reproduction,
      and distribution as defined by Sections 1 through 9 of this document.

      "Licensor" shall mean the copyright owner or entity authorized by
      the copyright owner that is granting the License.

      "Legal Entity" shall mean the union of the acting entity and all
      other entities that control, are controlled by, or are under common
      control with that entity. For the purposes of this definition,
      "control" means (i) the power, direct or indirect, to cause the
      direction or management of such entity, whether by contract or
      otherwise, or (ii) ownership of fifty percent (50%) or more of the
      outstanding shares, or (iii) beneficial ownership of such entity.

      "You" (or "Your") shall mean an individual or Legal Entity
      exercising permissions granted by this License.

      "Source" form shall mean the preferred form for making modifications,
      including but not limited to software source code, documentation
      source, and configuration files.

      "Object" form shall mean any form resulting from mechanical
      transformation or translation of a Source form, including but
      not limited to compiled object code, generated documentation,
      and conversions to other media types.

      "Work" shall mean the work of authorship, whether in Source or
      Object form, made available under the License, as indicated by a
      copyright notice that is included in or attached to the work
      (an example is provided in the Appendix below).

      "Derivative Works" shall mean any work, whether in Source or Object
      form, that is based on (or derived from) the Work and for which the
      editorial revisions, annotations, elaborations, or other modifications
      represent, as a whole, an original work of authorship. For the purposes
      of this License, Derivative Works shall not include works that remain
      separable from, or merely link (or bind by name) to the interfaces of,
      the Work and Derivative Works thereof.

      "Contribution" shall mean any work of authorship, including
      the original version of the Work and any modifications or additions
      to that Work or Derivative Works thereof, that is intentionally
      submitted to Licensor for inclusion in the Work by the copyright owner
      or by an individual or Legal Entity authorized to submit on behalf of
      the copyright owner. For the purposes of this definition, "submitted"
      means any form of electronic, verbal, or written communication sent
      to the Licensor or its representatives, including but not limited to
      communication on electronic mailing lists, source code control systems,
      and issue tracking systems that are managed by, or on behalf of, the
      Licensor for the purpose of discussing and improving the Work, but
      excluding communication that is conspicuously marked or otherwise
      designated in writing by the copyright owner as "Not a Contribution."

      "Contributor" shall mean Licensor and any individual or Legal Entity
      on behalf of whom a Contribution has been received by Licensor and
      subsequently incorporated within the Work.

   2. Grant of Copyright License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      copyright license to reproduce, prepare Derivative Works of,
      publicly display, publicly perform, sublicense, and distribute the
      Work and such Derivative Works in Source or Object form.

   3. Grant of Patent License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      (except as stated in this section) patent license to make, have made,
      use, offer to sell, sell, import, and otherwise transfer the Work,
      where such license applies only to those patent claims licensable
      by such Contributor that are necessarily infringed by their
      Contribution(s) alone or by combination of their Contribution(s)
      with the Work to which such Contribution(s) was submitted. If You
      institute patent litigation against any entity (including a
      cross-claim or counterclaim in a lawsuit) alleging that the Work
      or a Contribution incorporated within the Work constitutes direct
      or contributory patent infringement, then any patent licenses
      granted to You under this License for that Work shall terminate
      as of the date such litigation is filed.

   4. Redistribution. You may reproduce and distribute copies of the
      Work or Derivative Works thereof in any medium, with or without
      modifications, and in Source or Object form, provided that You
      meet the following conditions:

      (a) You must give any other recipients of the Work or
          Derivative Works a copy of this License; and

      (b) You must cause any modified files to carry prominent notices
          stating that You changed the files; and

      (c) You must retain, in the Source form of any Derivative Works
          that You distribute, all copyright, patent, trademark, and
          attribution notices from the Source form of the Work,
          excluding those notices that do not pertain to any part of
          the Derivative Works; and

      (d) If the Work includes a "NOTICE" text file as part of its
          distribution, then any Derivative Works that You distribute must
          include a readable copy of the attribution notices contained
          within such NOTICE file, excluding those notices that do not
          pertain to any part of the Derivative Works, in at least one
          of the following places: within a NOTICE text file distributed
          as part of the Derivative Works; within the Source form or
          documentation, if provided along with the Derivative Works; or,
          within a display generated by the Derivative Works, if and
          wherever such third-party notices normally appear. The contents
          of the NOTICE file are for informational purposes only and
          do not modify the License. You may add Your own attribution
          notices within Derivative Works that You distribute, alongside
          or as an addendum to the NOTICE text from the Work, provided
          that such additional attribution notices cannot be construed
          as modifying the License.

      You may add Your own copyright statement to Your modifications and
      may provide additional or different license terms and conditions
      for use, reproduction, or distribution of Your modifications, or
      for any such Derivative Works as a whole, provided Your use,
      reproduction, and distribution of the Work otherwise complies with
      the conditions stated in this License.

   5. Submission of Contributions. Unless You explicitly state otherwise,
      any Contribution intentionally submitted for inclusion in the Work
      by You to the Licensor shall be under the terms and conditions of
      this License, without any additional terms or conditions.
      Notwithstanding the above, nothing herein shall supersede or modify
      the terms of any separate license agreement you may have executed
      with Licensor regarding such Contributions.

   6. Trademarks. This License does not grant permission to use the trade
      names, trademarks, service marks, or product names of the Licensor,
      except as required for reasonable and customary use in describing the
      origin of the Work and reproducing the content of the NOTICE file.

   7. Disclaimer of Warranty. Unless required by applicable law or
      agreed to in writing, Licensor provides the Work (and each
      Contributor provides its Contributions) on an "AS IS" BASIS,
      WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or
      implied, including, without limitation, any warranties or conditions
      of TITLE, NON-INFRINGEMENT, MERCHANTABILITY, or FITNESS FOR A
      PARTICULAR PURPOSE. You are solely responsible for determining the
      appropriateness of using or redistributing the Work and assume any
      risks associated with Your exercise of permissions under this License.

   8. Limitation of Liability. In no event and under no legal theory,
      whether in tort (including negligence), contract, or otherwise,
      unless required by applicable law (such as deliberate and grossly
      negligent acts) or agreed to in writing, shall any Contributor be
      liable to You for damages, including any direct, indirect, special,
      incidental, or consequential damages of any character arising as a
      result of this License or out of the use or inability to use the
      Work (including but not limited to damages for loss of goodwill,
      work stoppage, computer failure or malfunction, or any and all
      other commercial damages or losses), even if such Contributor
      has been advised of the possibility of such damages.

   9. Accepting Warranty or Additional Liability. While redistributing
      the Work or Derivative Works thereof, You may choose to offer,
      and charge a fee for, acceptance of support, warranty, indemnity,
      or other liability obligations and/or rights consistent with this
      License. However, in accepting such obligations, You may act only
      on Your own behalf and on Your sole responsibility, not on behalf
      of any other Contributor, and only if You agree to indemnify,
      defend, and hold each Contributor harmless for any liability
      incurred by, or claims asserted against, such Contributor by reason
      of your accepting any such warranty or additional liability.

   END OF TERMS AND CONDITIONS

   APPENDIX: How to apply the Apache License to your work.

      To apply the Apache License to your work, attach the following
      boilerplate notice, with the fields enclosed by brackets "[]"
      replaced with your own identifying information. (Don't include
      the brackets!)  The text should be enclosed in the appropriate
      comment syntax for the file format. We also recommend that a
      file or class name and description of purpose be included on the
      same "printed page" as the copyright notice for easier
      identification within third-party archives.

   Copyright [yyyy] [name of copyright owner]

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.

========================================================================
jai-imageio
========================================================================

Copyright (c) 2005 Sun Microsystems, Inc.
Copyright © 2010-2014 University of Manchester
Copyright © 2010-2015 Stian Soiland-Reyes
Copyright © 2015 Peter Hull
All Rights Reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions
are met:

- Redistribution of source code must retain the above copyright
  notice, this list of conditions and the following disclaimer.

- Redistribution in binary form must reproduce the above copyright
  notice, this list of conditions and the following disclaimer in
  the documentation and/or other materials provided with the
  distribution.

Neither the name of Sun Microsystems, Inc. or the names of
contributors may be used to endorse or promote products derived
from this software without specific prior written permission.

This software is provided "AS IS," without a warranty of any
kind. ALL EXPRESS OR IMPLIED CONDITIONS, REPRESENTATIONS AND
WARRANTIES, INCLUDING ANY IMPLIED WARRANTY OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE OR NON-INFRINGEMENT, ARE HEREBY
EXCLUDED. SUN MIDROSYSTEMS, INC. ("SUN") AND ITS LICENSORS SHALL
NOT BE LIABLE FOR ANY DAMAGES SUFFERED BY LICENSEE AS A RESULT OF
USING, MODIFYING OR DISTRIBUTING THIS SOFTWARE OR ITS
DERIVATIVES. IN NO EVENT WILL SUN OR ITS LICENSORS BE LIABLE FOR
ANY LOST REVENUE, PROFIT OR DATA, OR FOR DIRECT, INDIRECT, SPECIAL,
CONSEQUENTIAL, INCIDENTAL OR PUNITIVE DAMAGES, HOWEVER CAUSED AND
REGARDLESS OF THE THEORY OF LIABILITY, ARISING OUT OF THE USE OF OR
INABILITY TO USE THIS SOFTWARE, EVEN IF SUN HAS BEEN ADVISED OF THE
POSSIBILITY OF SUCH DAMAGES.

You acknowledge that this software is not designed or intended for
use in the design, construction, operation or maintenance of any
nuclear facility.

Source: https://github.com/zxing/zxing/blob/zxing-3.4.1/NOTICE

--------------------------------------------------------------------------------
NOTICES FOR BARCODE4J
--------------------------------------------------------------------------------

Barcode4J
Copyright 2002-2010 Jeremias Märki
Copyright 2005-2006 Dietmar Bürkle

Portions of this software were contributed under section 5 of the
Apache License. Contributors are listed under:
http://barcode4j.sourceforge.net/contributors.html

--------------------------------------------------------------------------------
NOTICES FOR JCOMMANDER
--------------------------------------------------------------------------------

Copyright 2010 Cedric Beust cedric@beust.com

## AndroidX — resolved runtime modules

Exact-version Maven POMs were retrieved successfully for every module listed below. Each declares Apache Software License, Version 2.0. Source archives were retrieved without errors; the collector found copyright headers but no matching standalone notice files. The source headers and any other required notices still need manual review. The upstream Apache licence is included in LICENSE.

- `androidx.activity:activity:1.8.1` — [POM](https://dl.google.com/dl/android/maven2/androidx/activity/activity/1.8.1/activity-1.8.1.pom)
- `androidx.annotation:annotation-experimental:1.4.0` — [POM](https://dl.google.com/dl/android/maven2/androidx/annotation/annotation-experimental/1.4.0/annotation-experimental-1.4.0.pom)
- `androidx.annotation:annotation-jvm:1.6.0` — [POM](https://dl.google.com/dl/android/maven2/androidx/annotation/annotation-jvm/1.6.0/annotation-jvm-1.6.0.pom)
- `androidx.arch.core:core-common:2.2.0` — [POM](https://dl.google.com/dl/android/maven2/androidx/arch/core/core-common/2.2.0/core-common-2.2.0.pom)
- `androidx.arch.core:core-runtime:2.2.0` — [POM](https://dl.google.com/dl/android/maven2/androidx/arch/core/core-runtime/2.2.0/core-runtime-2.2.0.pom)
- `androidx.collection:collection:1.1.0` — [POM](https://dl.google.com/dl/android/maven2/androidx/collection/collection/1.1.0/collection-1.1.0.pom)
- `androidx.concurrent:concurrent-futures:1.1.0` — [POM](https://dl.google.com/dl/android/maven2/androidx/concurrent/concurrent-futures/1.1.0/concurrent-futures-1.1.0.pom)
- `androidx.core:core-ktx:1.13.1` — [POM](https://dl.google.com/dl/android/maven2/androidx/core/core-ktx/1.13.1/core-ktx-1.13.1.pom)
- `androidx.core:core:1.13.1` — [POM](https://dl.google.com/dl/android/maven2/androidx/core/core/1.13.1/core-1.13.1.pom)
- `androidx.customview:customview:1.0.0` — [POM](https://dl.google.com/dl/android/maven2/androidx/customview/customview/1.0.0/customview-1.0.0.pom)
- `androidx.fragment:fragment:1.8.5` — [POM](https://dl.google.com/dl/android/maven2/androidx/fragment/fragment/1.8.5/fragment-1.8.5.pom)
- `androidx.interpolator:interpolator:1.0.0` — [POM](https://dl.google.com/dl/android/maven2/androidx/interpolator/interpolator/1.0.0/interpolator-1.0.0.pom)
- `androidx.lifecycle:lifecycle-common:2.6.2` — [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-common/2.6.2/lifecycle-common-2.6.2.pom)
- `androidx.lifecycle:lifecycle-livedata-core:2.6.2` — [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-livedata-core/2.6.2/lifecycle-livedata-core-2.6.2.pom)
- `androidx.lifecycle:lifecycle-livedata:2.6.2` — [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-livedata/2.6.2/lifecycle-livedata-2.6.2.pom)
- `androidx.lifecycle:lifecycle-runtime:2.6.2` — [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-runtime/2.6.2/lifecycle-runtime-2.6.2.pom)
- `androidx.lifecycle:lifecycle-viewmodel-savedstate:2.6.2` — [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel-savedstate/2.6.2/lifecycle-viewmodel-savedstate-2.6.2.pom)
- `androidx.lifecycle:lifecycle-viewmodel:2.6.2` — [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel/2.6.2/lifecycle-viewmodel-2.6.2.pom)
- `androidx.loader:loader:1.0.0` — [POM](https://dl.google.com/dl/android/maven2/androidx/loader/loader/1.0.0/loader-1.0.0.pom)
- `androidx.profileinstaller:profileinstaller:1.3.1` — [POM](https://dl.google.com/dl/android/maven2/androidx/profileinstaller/profileinstaller/1.3.1/profileinstaller-1.3.1.pom)
- `androidx.savedstate:savedstate:1.2.1` — [POM](https://dl.google.com/dl/android/maven2/androidx/savedstate/savedstate/1.2.1/savedstate-1.2.1.pom)
- `androidx.startup:startup-runtime:1.1.1` — [POM](https://dl.google.com/dl/android/maven2/androidx/startup/startup-runtime/1.1.1/startup-runtime-1.1.1.pom)
- `androidx.tracing:tracing:1.0.0` — [POM](https://dl.google.com/dl/android/maven2/androidx/tracing/tracing/1.0.0/tracing-1.0.0.pom)
- `androidx.versionedparcelable:versionedparcelable:1.1.1` — [POM](https://dl.google.com/dl/android/maven2/androidx/versionedparcelable/versionedparcelable/1.1.1/versionedparcelable-1.1.1.pom)
- `androidx.viewpager:viewpager:1.0.0` — [POM](https://dl.google.com/dl/android/maven2/androidx/viewpager/viewpager/1.0.0/viewpager-1.0.0.pom)

## Kotlin, Kotlin Coroutines and JetBrains Annotations — resolved runtime artifacts

Each exact-version POM declares Apache-2.0; the source archives were collected without fetch/parse errors. No matching standalone notice files were detected by the collector. This does not waive copyright or other notice obligations. Full licence in LICENSE; source headers remain to be reviewed.

- `org.jetbrains.kotlin:kotlin-stdlib-common:1.8.22` — [POM](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib-common/1.8.22/kotlin-stdlib-common-1.8.22.pom)
- `org.jetbrains.kotlin:kotlin-stdlib-jdk7:1.8.22` — [POM](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib-jdk7/1.8.22/kotlin-stdlib-jdk7-1.8.22.pom)
- `org.jetbrains.kotlin:kotlin-stdlib-jdk8:1.8.22` — [POM](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib-jdk8/1.8.22/kotlin-stdlib-jdk8-1.8.22.pom)
- `org.jetbrains.kotlin:kotlin-stdlib:1.8.22` — [POM](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/1.8.22/kotlin-stdlib-1.8.22.pom)
- `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.6.4` — [POM](https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-android/1.6.4/kotlinx-coroutines-android-1.6.4.pom)
- `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.6.4` — [POM](https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.6.4/kotlinx-coroutines-core-jvm-1.6.4.pom)
- `org.jetbrains:annotations:13.0` — [POM](https://repo.maven.apache.org/maven2/org/jetbrains/annotations/13.0/annotations-13.0.pom)

## Google Guava — resolved runtime artifact

- `com.google.guava:listenablefuture:1.0` — Apache-2.0 inherited from its parent POM; no direct licence declaration in the artifact POM. No standalone notice files were detected by the source collector. Source copyright and additional notice review remains outstanding.

## Exact-version source copyright evidence

Source: private dependency inventory run 48019844855 (36 coordinates; 150 detected header lines; all 150 logged). The lines below preserve the detected upstream wording, including apparent typographical errors. They are grouped by exact Maven coordinate. This is a conservative source attribution inventory, not proof that every source file is packaged or every multiline notice has been captured. The full Apache-2.0 licence is supplied separately; Paho EPL-2.0 and EDL-1.0 texts are reproduced above. Additional source-level review remains required before public distribution.

### androidx.activity:activity:1.8.1

- * Copyright (C) 2020 The Android Open Source Project
- * Copyright 2018 The Android Open Source Project
- * Copyright 2019 The Android Open Source Project
- * Copyright 2020 The Android Open Source Project
- * Copyright 2021 The Android Open Source Project
- * Copyright 2022 The Android Open Source Project
- * Copyright 2023 The Android Open Source Project

### androidx.annotation:annotation-experimental:1.4.0

- * Copyright 2019 The Android Open Source Project
- * Copyright 2020 The Android Open Source Project

### androidx.annotation:annotation-jvm:1.6.0

- * Copyright (C) 2013 The Android Open Source Project
- * Copyright (C) 2014 The Android Open Source Project
- * Copyright (C) 2015 The Android Open Source Project
- * Copyright (C) 2016 The Android Open Source Project
- * Copyright (C) 2017 The Android Open Source Project
- * Copyright (C) 2020 The Android Open Source Project
- * Copyright (C) 2021 The Android Open Source Project
- * Copyright (C) 2022 The Android Open Source Project
- * Copyright 2018 The Android Open Source Project
- * Copyright 2019 The Android Open Source Project
- * Copyright 2021 The Android Open Source Project

### androidx.arch.core:core-common:2.2.0

- * Copyright 2018 The Android Open Source Project

### androidx.arch.core:core-runtime:2.2.0

- * Copyright (C) 2017 The Android Open Source Project

### androidx.collection:collection:1.1.0

- * Copyright 2018 The Android Open Source Project

### androidx.concurrent:concurrent-futures:1.1.0

- * Copyright 2018 The Android Open Source Project

### androidx.core:core-ktx:1.13.1

- * Copyright (C) 2017 The Android Open Source Project
- * Copyright (C) 2018 The Android Open Source Project
- * Copyright (C) 20188 The Android Open Source Project
- * Copyright (C) 2019 The Android Open Source Project
- * Copyright 2018 The Android Open Source Project
- * Copyright 2022 The Android Open Source Project

### androidx.core:core:1.13.1

- * Copyright (C) 2009 The Android Open Source Project
- * Copyright (C) 2011 The Android Open Source Project
- * Copyright (C) 2012 The Android Open Source Project
- * Copyright (C) 2013 The Android Open Source Project
- * Copyright (C) 2014 The Android Open Source Project
- * Copyright (C) 2015 The Android Open Source Project
- * Copyright (C) 2016 The Android Open Source Project
- * Copyright (C) 2017 The Android Open Source Project
- * Copyright (C) 2018 The Android Open Source Project
- * Copyright (C) 2019 The Android Open Source Project
- * Copyright (C) 2021 The Android Open Source Project
- * Copyright (C) 2022 The Android Open Source Project
- * Copyright (C) 2023 The Android Open Source Project
- * Copyright 2015 The Android Open Source Project
- * Copyright 2017 The Android Open Source Project
- * Copyright 2018 The Android Open Source Project
- * Copyright 2019 The Android Open Source Project
- * Copyright 2020 The Android Open Source Project
- * Copyright 2021 The Android Open Source Project
- * Copyright 2022 The Android Open Source Project
- * Copyright 2023 The Android Open Source Project

### androidx.customview:customview:1.0.0

- * Copyright 2018 The Android Open Source Project

### androidx.fragment:fragment:1.8.5

- * Copyright 2018 The Android Open Source Project
- * Copyright 2019 The Android Open Source Project
- * Copyright 2020 The Android Open Source Project
- * Copyright 2021 The Android Open Source Project
- * Copyright 2022 The Android Open Source Project
- * Copyright 2023 The Android Open Source Project

### androidx.interpolator:interpolator:1.0.0

- * Copyright 2018 The Android Open Source Project

### androidx.lifecycle:lifecycle-common:2.6.2

- * Copyright (C) 2017 The Android Open Source Project
- * Copyright 2018 The Android Open Source Project
- * Copyright 2019 The Android Open Source Project

### androidx.lifecycle:lifecycle-livedata-core:2.6.2

- * Copyright (C) 2017 The Android Open Source Project

### androidx.lifecycle:lifecycle-livedata:2.6.2

- * Copyright (C) 2017 The Android Open Source Project

### androidx.lifecycle:lifecycle-runtime:2.6.2

- * Copyright (C) 2017 The Android Open Source Project
- * Copyright 2019 The Android Open Source Project

### androidx.lifecycle:lifecycle-viewmodel-savedstate:2.6.2

- * Copyright 2018 The Android Open Source Project
- * Copyright 2019 The Android Open Source Project
- * Copyright 2021 The Android Open Source Project

### androidx.lifecycle:lifecycle-viewmodel:2.6.2

- * Copyright (C) 2017 The Android Open Source Project
- * Copyright 2019 The Android Open Source Project
- * Copyright 2020 The Android Open Source Project
- * Copyright 2021 The Android Open Source Project
- * Copyright 2022 The Android Open Source Project
- * Copyright 2023 The Android Open Source Project

### androidx.loader:loader:1.0.0

- * Copyright 2018 The Android Open Source Project

### androidx.profileinstaller:profileinstaller:1.3.1

- * Copyright (C) 2021 The Android Open Source Project
- * Copyright 2021 The Android Open Source Project
- * Copyright 2022 The Android Open Source Project

### androidx.savedstate:savedstate:1.2.1

- * Copyright 2018 The Android Open Source Project
- * Copyright 2019 The Android Open Source Project
- * Copyright 2020 The Android Open Source Project

### androidx.startup:startup-runtime:1.1.1

- * Copyright 2020 The Android Open Source Project

### androidx.tracing:tracing:1.0.0

- * Copyright 2020 The Android Open Source Project

### androidx.versionedparcelable:versionedparcelable:1.1.1

- * Copyright 2018 The Android Open Source Project

### androidx.viewpager:viewpager:1.0.0

- * Copyright 2018 The Android Open Source Project

### com.google.guava:listenablefuture:1.0

- * Copyright (C) 2007 The Guava Authors

### com.google.zxing:core:3.4.1

- * Copyright (C) 2010 ZXing authors
- * Copyright (C) 2012 ZXing authors
- * Copyright 2006 Jeremias Maerki
- * Copyright 2006 Jeremias Maerki in part, and ZXing Authors in part
- * Copyright 2006 Jeremias Maerki.
- * Copyright 2006-2007 Jeremias Maerki.
- * Copyright 2007 Jeremias Maerki.
- * Copyright 2007 ZXing authors
- * Copyright 2008 ZXing authors
- * Copyright 2009 ZXing authors
- * Copyright 2010 ZXing authors
- * Copyright 2011 ZXing authors
- * Copyright 2012 ZXing authors
- * Copyright 2013 ZXing authors
- * Copyright 2014 ZXing authors
- * Copyright 2015 ZXing authors
- Copyright (C) 2010 ZXing authors

### com.journeyapps:zxing-android-embedded:4.3.0

- * Copyright (C) 2008 ZXing authors
- * Copyright (C) 2010 ZXing authors
- * Copyright (C) 2012 ZXing authors
- * Copyright (C) 2013 ZXing authors
- * Copyright (C) 2014 ZXing authors
- * Copyright 2009 ZXing authors

### org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5

- * Copyright (c) 2009, 2012 IBM Corp.
- * Copyright (c) 2009, 2014 IBM Corp.
- * Copyright (c) 2009, 2015 IBM Corp.
- * Copyright (c) 2009, 2016 IBM Corp.
- * Copyright (c) 2009, 2018 IBM Corp and others.
- * Copyright (c) 2009, 2018 IBM Corp.
- * Copyright (c) 2009, 2019 IBM Corp.
- * Copyright (c) 2013, 2015 IBM Corp.
- * Copyright (c) 2014 IBM Corp.
- * Copyright (c) 2014, 2018 IBM Corp.
- * Copyright (c) 2015 IBM Corp.
- * Copyright (c) 2016 IBM Corp.
- * Copyright (c) 2016, 2018 IBM Corp.
- * Copyright (c) 2017 BMW Car IT GmbH.

### org.jetbrains.kotlin:kotlin-stdlib-common:1.8.22

- * Copyright 2007 Google Inc.
- * Copyright 2010-2016 JetBrains s.r.o.
- * Copyright 2010-2018 JetBrains s.r.o. and Kotlin Programming Language contributors.
- * Copyright 2010-2019 JetBrains s.r.o. and Kotlin Programming Language contributors.
- * Copyright 2010-2020 JetBrains s.r.o. and Kotlin Programming Language contributors.
- * Copyright 2010-2021 JetBrains s.r.o. and Kotlin Programming Language contributors.
- * Copyright 2010-2022 JetBrains s.r.o. and Kotlin Programming Language contributors.
- * Copyright 2010-2023 JetBrains s.r.o. and Kotlin Programming Language contributors.
- // Copyright 2011 The Guava Authors

### org.jetbrains.kotlin:kotlin-stdlib-jdk7:1.8.22

No matching copyright header lines detected by the collector; absence is not a licence exemption.

### org.jetbrains.kotlin:kotlin-stdlib-jdk8:1.8.22

No matching copyright header lines detected by the collector; absence is not a licence exemption.

### org.jetbrains.kotlin:kotlin-stdlib:1.8.22

- * Copyright 2010-2015 JetBrains s.r.o.
- * Copyright 2010-2016 JetBrains s.r.o.
- * Copyright 2010-2017 JetBrains s.r.o.
- * Copyright 2010-2018 JetBrains s.r.o. and Kotlin Programming Language contributors.
- * Copyright 2010-2019 JetBrains s.r.o. and Kotlin Programming Language contributors.
- * Copyright 2010-2020 JetBrains s.r.o. and Kotlin Programming Language contributors.
- * Copyright 2010-2021 JetBrains s.r.o. and Kotlin Programming Language contributors.
- * Copyright 2010-2022 JetBrains s.r.o. and Kotlin Programming Language contributors.
- * Copyright 2010-2023 JetBrains s.r.o. and Kotlin Programming Language contributors.

### org.jetbrains.kotlinx:kotlinx-coroutines-android:1.6.4

- * Copyright 2016-2021 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.

### org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.6.4

- * Copyright 2016-2020 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
- * Copyright 2016-2021 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
- * Copyright 2016-2022 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.

### org.jetbrains:annotations:13.0

- * Copyright 2000-2009 JetBrains s.r.o.
- * Copyright 2000-2012 JetBrains s.r.o.
- * Copyright 2000-2013 JetBrains s.r.o.
- * Copyright 2006 Sascha Weinreuter

## Exact-tag upstream supplemental notices — 8 December 2026

These are additional upstream notices and licence terms, not a change to AvoCARDo's Apache-2.0 licence or a declaration that every repository-wide component is packaged. Kotlin's exact-tag [licensing inventory](https://github.com/JetBrains/kotlin/blob/v1.8.22/license/README.md) identifies GWT-derived collections (2007–08 Google Inc., Apache-2.0), Guava-derived unsigned utilities (2011 The Guava Authors, Apache-2.0), and JVM math derived from Boost (Eric Ford and Hubert Holin, 2001, BSL-1.0). Retain these attributions and the full BSL text. The Apache text is in LICENSE. Compiler-only and test-only components are not treated as runtime dependencies. Coroutines' repository also includes a documentation theme licence; no theme is identified in the Android runtime inventory. Paho source remains available at [v1.2.5](https://github.com/eclipse-paho/paho.mqtt.java/tree/v1.2.5); both upstream licence texts and notices are retained rather than assuming all individual source files are permissively licensed. No modification of the Paho library source is claimed.

### Paho project NOTICE

Source: https://github.com/eclipse-paho/paho.mqtt.java/blob/v1.2.5/NOTICE

~~~text
# Notices for Paho

This content is produced and maintained by the Eclipse Paho project.

 * Project home: https://projects.eclipse.org/projects/iot.paho

## Trademarks

Eclipse Paho is a trademark of the Eclipse Foundation. 
Eclipse, and the Eclipse Logo are registered trademarks of the Eclipse Foundation.

## Copyright

All content is the property of the respective authors or their employers.
For more information regarding authorship of content, please consult the
listed source code repository logs.

## Declared Project Licenses

This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0
 * and Eclipse Distribution License v1.0 which accompany this distribution. 
 *
 * The Eclipse Public License is available at 
 *    https://www.eclipse.org/legal/epl-2.0/
 * and the Eclipse Distribution License is available at 
 *   https://www.eclipse.org/org/documents/edl-v10.php

SPDX-License-Identifier: EPL-2.0

## Source Code

Some of the project maintains the following relevant source code repositories:

 * https://github.com/eclipse/paho.mqtt.java
 * https://github.com/eclipse/paho.mqtt.testing

## Third-party Content


## Cryptography

Content may contain encryption software. The country in which you are currently
may have restrictions on the import, possession, and use, and/or re-export to
another country, of encryption software. BEFORE using any encryption software,
please check the country's laws, regulations and policies concerning the import,
possession, or use, and re-export of encryption software, to see if this is
permitted.
~~~

### ZXing repository NOTICE (conservatively retained in full; JCommander is not a resolved runtime dependency)

Source: https://github.com/zxing/zxing/blob/zxing-3.4.1/NOTICE

~~~text
--------------------------------------------------------------------------------
NOTICES FOR BARCODE4J
--------------------------------------------------------------------------------

Barcode4J
Copyright 2002-2010 Jeremias Märki
Copyright 2005-2006 Dietmar Bürkle

Portions of this software were contributed under section 5 of the
Apache License. Contributors are listed under:
http://barcode4j.sourceforge.net/contributors.html

--------------------------------------------------------------------------------
NOTICES FOR JCOMMANDER
--------------------------------------------------------------------------------

Copyright 2010 Cedric Beust cedric@beust.com
~~~

### Kotlin coroutines library NOTICE

Source: https://github.com/Kotlin/kotlinx.coroutines/blob/1.6.4/license/NOTICE.txt

~~~text
=========================================================================
==  NOTICE file corresponding to the section 4 d of                    ==
==  the Apache License, Version 2.0,                                   ==
==  in this case for the kotlinx.coroutines library.                   ==
=========================================================================

kotlinx.coroutines library.
Copyright 2016-2021 JetBrains s.r.o and respective authors and developers
~~~

### Kotlin standard library — Boost Software License 1.0

Source: https://github.com/JetBrains/kotlin/blob/v1.8.22/license/third_party/boost_LICENSE.txt

~~~text
Boost Software License - Version 1.0 - August 17th, 2003

Permission is hereby granted, free of charge, to any person or organization
obtaining a copy of the software and accompanying documentation covered by
this license (the "Software") to use, reproduce, display, distribute,
execute, and transmit the Software, and to prepare derivative works of the
Software, and to permit third-parties to whom the Software is furnished to
do so, all subject to the following:

The copyright notices in the Software and this entire statement, including
the above license grant, this restriction and the following disclaimer,
must be included in all copies of the Software, in whole or in part, and
all derivative works of the Software, unless such copies or derivative
works are solely in the form of machine-executable object code generated by
a source language processor.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE, TITLE AND NON-INFRINGEMENT. IN NO EVENT
SHALL THE COPYRIGHT HOLDERS OR ANYONE DISTRIBUTING THE SOFTWARE BE LIABLE
FOR ANY DAMAGES OR OTHER LIABILITY, WHETHER IN CONTRACT, TORT OR OTHERWISE,
ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER
DEALINGS IN THE SOFTWARE.
~~~
